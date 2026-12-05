package com.ashkan.industrial.webhook;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

/** Phase 78: secure HMAC v2 delivery, replay-resistant timestamp signing and exponential retry. */
public final class WebhookDispatcher {
    private final WebhookRepository repo;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    public WebhookDispatcher(WebhookRepository repo){this.repo=repo;}
    public int dispatchPending(int limit){int done=0;try{for(long id:repo.pendingIds(limit)){if(deliver(id))done++;}}catch(Exception ignored){}return done;}
    public boolean deliver(long id){
        try {
            var d=repo.payload(id); if(d==null)return false;
            String body="{\"eventType\":"+json(d.eventType())+",\"entity\":"+json(d.entity())+",\"entityId\":"+(d.entityId()==null?"null":d.entityId())+",\"actor\":"+json(d.actor())+",\"occurredAt\":"+json(d.occurredAt())+",\"correlationId\":"+json(d.correlationId())+"}";
            String url=WebhookSecurity.validateUrl(d.url());
            String timestamp=String.valueOf(Instant.now().getEpochSecond());
            String signature="t="+timestamp+",v1="+WebhookSecurity.hmac(repo.signingSecret(d),timestamp+"."+body);
            HttpRequest req=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(d.timeoutSeconds())).header("Content-Type","application/json").header("X-Ashkan-Event",d.eventType()).header("X-Ashkan-Signature",signature).header("X-Ashkan-Timestamp",timestamp).header("X-Ashkan-Delivery",String.valueOf(d.id())).header("X-Ashkan-Idempotency-Key",d.correlationId()).POST(HttpRequest.BodyPublishers.ofString(body,StandardCharsets.UTF_8)).build();
            HttpResponse<String> res=client.send(req,HttpResponse.BodyHandlers.ofString());
            boolean ok=res.statusCode()>=200&&res.statusCode()<300;
            repo.markAttempt(d.id(),ok,res.statusCode(),ok?null:truncate(res.body()),d.maxAttempts());
            return ok;
        } catch(Exception e){
            try{var d=repo.payload(id);repo.markAttempt(id,false,0,truncate(e.getMessage()),d==null?8:d.maxAttempts());}catch(Exception ignored){}
            return false;
        }
    }
    private static String json(String s){if(s==null)return "null";return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n").replace("\r","\\r")+"\"";}
    private static String truncate(String s){if(s==null)return null;return s.length()>1900?s.substring(0,1900):s;}
}
