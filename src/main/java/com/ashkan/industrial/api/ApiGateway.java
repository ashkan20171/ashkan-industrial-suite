package com.ashkan.industrial.api;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.AuditService;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import com.sun.net.httpserver.*;

/** Phase 76: localhost-first REST gateway for future web/mobile/integration clients. */
public final class ApiGateway implements AutoCloseable {
    private final ApiKeyRepository keys; private final int port; private final int rateLimit;
    private HttpServer server; private final ConcurrentHashMap<String,Window> windows=new ConcurrentHashMap<>();
    private record Window(long started,long count){}
    public ApiGateway(ApiKeyRepository keys){this(keys,8765,60);}
    public ApiGateway(ApiKeyRepository keys,int port,int rateLimit){this.keys=keys;this.port=port;this.rateLimit=Math.max(10,rateLimit);}
    public synchronized void start() throws IOException {if(server!=null)return;server=HttpServer.create(new InetSocketAddress("127.0.0.1",port),64);server.createContext("/api/v1/health",this::health);server.createContext("/api/v1/me",this::me);server.createContext("/api/v1/records",this::records);server.createContext("/api/v1/integration/events",this::integration);server.setExecutor(Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"ashkan-api");t.setDaemon(true);return t;}));server.start();}
    public synchronized boolean running(){return server!=null;}
    public int port(){return port;}
    private void health(HttpExchange x)throws IOException{if(!"GET".equalsIgnoreCase(x.getRequestMethod())){send(x,405,"METHOD_NOT_ALLOWED");return;}sendJson(x,200,"{\"status\":\"UP\",\"service\":\"Ashkan Industrial Suite API\",\"version\":\"v1\"}");}
    private void me(HttpExchange x)throws IOException{withPrincipal(x,"API_ME",p->{if(!p.context().can("API_ACCESS"))return response(403,"FORBIDDEN");return response(200,"{\"username\":"+json(p.username())+",\"superAdmin\":"+p.superAdmin()+",\"companyId\":"+num(p.companyId())+",\"branchId\":"+num(p.branchId())+",\"unitId\":"+num(p.unitId())+"}");});}
    private void records(HttpExchange x)throws IOException{withPrincipal(x,"API_RECORDS",p->{if(!p.context().can("API_ACCESS")||!p.context().can("ERP_RECORD_VIEW"))return response(403,"ERP_RECORD_VIEW_REQUIRED");int limit=parseLimit(x.getRequestURI().getQuery());List<String> rows=new ArrayList<>();StringBuilder q=new StringBuilder("select id,entity_type,name,version,active from erp_records where 1=1");List<Object>a=new ArrayList<>();if(!p.superAdmin()){if(p.companyId()==null)q.append(" and 1=0");else{q.append(" and company_id=?");a.add(p.companyId());if(p.branchId()!=null){q.append(" and branch_id=?");a.add(p.branchId());}if(p.unitId()!=null){q.append(" and unit_id=?");a.add(p.unitId());}}}q.append(" order by id desc limit ").append(limit);try(var c=Database.openUnscoped();var ps=c.prepareStatement(q.toString())){for(int i=0;i<a.size();i++)ps.setObject(i+1,a.get(i));try(var rs=ps.executeQuery()){while(rs.next())rows.add("{\"id\":"+rs.getLong(1)+",\"entityType\":"+json(rs.getString(2))+",\"name\":"+json(rs.getString(3))+",\"version\":"+rs.getInt(4)+",\"active\":"+(rs.getInt(5)==1)+"}");}}catch(Exception e){return response(500,"DATABASE_ERROR");}return response(200,"{\"data\":["+String.join(",",rows)+"],\"count\":"+rows.size()+"}");});}
    private void integration(HttpExchange x)throws IOException{withPrincipal(x,"API_INTEGRATION_EVENTS",p->{if(!p.context().can("API_ACCESS")||!p.context().can("INTEGRATION_VIEW"))return response(403,"INTEGRATION_VIEW_REQUIRED");try{List<String> rows=new ArrayList<>();String q="select id,event_type,entity,status,attempts,occurred_at,correlation_id from integration_events where 1=1";if(!p.superAdmin()){if(p.companyId()==null)q+=" and 1=0";else{q+=" and company_id="+p.companyId();if(p.branchId()!=null)q+=" and branch_id="+p.branchId();if(p.unitId()!=null)q+=" and unit_id="+p.unitId();}}q+=" order by id desc limit 100";try(var c=Database.openUnscoped();var s=c.createStatement();var rs=s.executeQuery(q)){while(rs.next())rows.add("{\"id\":"+rs.getLong(1)+",\"eventType\":"+json(rs.getString(2))+",\"entity\":"+json(rs.getString(3))+",\"status\":"+json(rs.getString(4))+",\"attempts\":"+rs.getInt(5)+",\"occurredAt\":"+json(rs.getString(6))+",\"correlationId\":"+json(rs.getString(7))+"}");}return response(200,"{\"data\":["+String.join(",",rows)+"]}");}catch(Exception e){return response(500,"DATABASE_ERROR");}});}
    private void withPrincipal(HttpExchange x,String action,java.util.function.Function<ApiKeyRepository.Principal,Response> fn)throws IOException{if(!"GET".equalsIgnoreCase(x.getRequestMethod())){send(x,405,"METHOD_NOT_ALLOWED");return;}String raw=x.getRequestHeaders().getFirst("X-API-Key");if(raw==null||raw.isBlank()){String auth=x.getRequestHeaders().getFirst("Authorization");if(auth!=null&&auth.startsWith("Bearer "))raw=auth.substring(7).trim();}if(raw==null||raw.isBlank()){send(x,401,"API_KEY_REQUIRED");return;}String bucket=raw.length()>16?raw.substring(0,16):raw; if(!allow(bucket)){send(x,429,"RATE_LIMITED");return;}try{ApiKeyRepository.Principal p=keys.authenticate(raw);if(p==null){send(x,401,"INVALID_API_KEY");return;}try(var c=Database.open()){AuditService.record(c,p.context(),action,"api_gateway",null,"method=GET path="+x.getRequestURI().getPath());}Response r=fn.apply(p);sendJson(x,r.code(),r.body());}catch(Exception e){send(x,500,"INTERNAL_ERROR");}}
    private boolean allow(String key){long now=System.currentTimeMillis();windows.compute(key,(k,w)->w==null||now-w.started>=60000?new Window(now,1):new Window(w.started,w.count+1));Window w=windows.get(key);return w!=null&&w.count<=rateLimit;}
    private int parseLimit(String query){if(query==null)return 100;for(String p:query.split("&")){if(p.startsWith("limit="))try{return Math.max(1,Math.min(500,Integer.parseInt(p.substring(6))));}catch(Exception ignored){}}return 100;}
    private record Response(int code,String body){}
    private Response response(int c,String b){return new Response(c,"{\"error\":"+json(b)+"}");}
    private static void send(HttpExchange x,int code,String text)throws IOException{sendJson(x,code,"{\"error\":"+json(text)+"}");}
    private static void sendJson(HttpExchange x,int code,String body)throws IOException{byte[] b=body.getBytes(StandardCharsets.UTF_8);x.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");x.getResponseHeaders().set("Cache-Control","no-store");x.sendResponseHeaders(code,b.length);try(OutputStream o=x.getResponseBody()){o.write(b);}}
    private static String json(String s){if(s==null)return "null";return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\r","\\r").replace("\n","\\n")+"\"";}
    private static String num(Long n){return n==null?"null":String.valueOf(n);}
    @Override public synchronized void close(){if(server!=null){server.stop(0);server=null;}windows.clear();}
}
