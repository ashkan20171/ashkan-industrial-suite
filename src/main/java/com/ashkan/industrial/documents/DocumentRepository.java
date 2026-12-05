package com.ashkan.industrial.documents;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;

public final class DocumentRepository {
    public record Document(long id,String documentNo,String title,String category,String module,String entityType,long entityId,String fileName,long sizeBytes,int currentVersion,String status,String owner,String updatedAt) {}
    public record Version(long id,int version,String fileName,long sizeBytes,String sha256,String uploadedBy,String createdAt,String path) {}

    private final SecurityContext security;
    private final Path root=Path.of(System.getProperty("user.home"),"AshkanIndustrialSuite","documents").toAbsolutePath();
    public DocumentRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("Permission denied: "+p);}

    public List<Document> documents(String search,String module,String category)throws SQLException{
        require("DOCUMENT_VIEW");
        List<Document> out=new ArrayList<>();
        StringBuilder q=new StringBuilder("select id,document_no,title,category,module,entity_type,entity_id,current_file_name,current_size,current_version,status,owner,updated_at from doc_documents where status<>'DELETED'");
        List<Object> args=new ArrayList<>();
        if(search!=null&&!search.isBlank()){q.append(" and (lower(document_no) like ? or lower(title) like ? or lower(current_file_name) like ? or lower(tags) like ?)");String s="%"+search.trim().toLowerCase()+"%";args.add(s);args.add(s);args.add(s);args.add(s);}
        if(module!=null&&!module.isBlank()&&!"همه".equals(module)){q.append(" and module=?");args.add(module);}
        if(category!=null&&!category.isBlank()&&!"همه".equals(category)){q.append(" and category=?");args.add(category);}
        q.append(" order by updated_at desc,id desc");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q.toString())){for(int i=0;i<args.size();i++)p.setObject(i+1,args.get(i));try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Document(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getLong(7),r.getString(8),r.getLong(9),r.getInt(10),r.getString(11),r.getString(12),r.getString(13)));}}
        return out;
    }

    public long create(String documentNo,String title,String category,String module,String entityType,long entityId,String tags,Path source)throws Exception{
        require("DOCUMENT_MANAGE"); validate(documentNo,title,source); Files.createDirectories(root);
        String stored=storedName(documentNo,1,source.getFileName().toString()); Path target=root.resolve(stored); Files.copy(source,target,StandardCopyOption.REPLACE_EXISTING);
        try(Connection c=Database.open()){c.setAutoCommit(false);try{
            long id;
            try(PreparedStatement p=c.prepareStatement("insert into doc_documents(document_no,title,category,module,entity_type,entity_id,tags,current_file_name,current_size,current_version,status,owner) values(?,?,?,?,?,?,?,?,?,1,'ACTIVE',?)",Statement.RETURN_GENERATED_KEYS)){
                p.setString(1,documentNo.trim());p.setString(2,title.trim());p.setString(3,category);p.setString(4,module);p.setString(5,entityType);p.setLong(6,entityId);p.setString(7,tags);p.setString(8,stored);p.setLong(9,Files.size(target));p.setString(10,security.username());p.executeUpdate();try(ResultSet k=p.getGeneratedKeys()){k.next();id=k.getLong(1);}}
            insertVersion(c,id,1,source.getFileName().toString(),target,security.username()); c.commit(); return id;
        }catch(Exception e){c.rollback();Files.deleteIfExists(target);throw e;}finally{c.setAutoCommit(true);}}
    }

    public void addVersion(long documentId,Path source)throws Exception{
        require("DOCUMENT_MANAGE"); if(source==null||!Files.isRegularFile(source))throw new IllegalArgumentException("فایل معتبر نیست");
        Files.createDirectories(root); int next;
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select current_version from doc_documents where id=? and status<>'DELETED'")){p.setLong(1,documentId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("سند یافت نشد");next=r.getInt(1)+1;}}
        String stored=storedName("DOC"+documentId,next,source.getFileName().toString());Path target=root.resolve(stored);Files.copy(source,target,StandardCopyOption.REPLACE_EXISTING);
        try(Connection c=Database.open()){c.setAutoCommit(false);try{insertVersion(c,documentId,next,source.getFileName().toString(),target,security.username());try(PreparedStatement p=c.prepareStatement("update doc_documents set current_file_name=?,current_size=?,current_version=?,owner=?,updated_at=CURRENT_TIMESTAMP where id=?")){p.setString(1,stored);p.setLong(2,Files.size(target));p.setInt(3,next);p.setString(4,security.username());p.setLong(5,documentId);p.executeUpdate();}c.commit();}catch(Exception e){c.rollback();Files.deleteIfExists(target);throw e;}finally{c.setAutoCommit(true);}}
    }

    public List<Version> versions(long documentId)throws SQLException{
        require("DOCUMENT_VIEW");List<Version> out=new ArrayList<>();
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select id,version,original_file_name,size_bytes,sha256,uploaded_by,created_at,stored_path from doc_versions where document_id=? order by version desc")){p.setLong(1,documentId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Version(r.getLong(1),r.getInt(2),r.getString(3),r.getLong(4),r.getString(5),r.getString(6),r.getString(7),r.getString(8)));}}
        return out;
    }

    public Path fileOf(Version v)throws IOException{require("DOCUMENT_VIEW");Path p=Path.of(v.path()).toAbsolutePath().normalize();if(!p.startsWith(root))throw new SecurityException("Invalid document path");if(!Files.isRegularFile(p))throw new IOException("فایل در آرشیو یافت نشد");return p;}
    public void archive(long documentId)throws SQLException{require("DOCUMENT_MANAGE");try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update doc_documents set status='ARCHIVED',updated_at=CURRENT_TIMESTAMP where id=? and status='ACTIVE'")){p.setLong(1,documentId);if(p.executeUpdate()==0)throw new IllegalStateException("سند قابل آرشیو نیست");}}

    private void validate(String no,String title,Path source)throws IOException{if(no==null||no.isBlank()||title==null||title.isBlank())throw new IllegalArgumentException("شماره و عنوان سند الزامی است");if(source==null||!Files.isRegularFile(source))throw new IllegalArgumentException("فایل معتبر نیست");if(Files.size(source)>50L*1024*1024)throw new IllegalArgumentException("حداکثر حجم فایل 50MB است");}
    private String storedName(String base,int version,String original){String safe=original.replaceAll("[^A-Za-z0-9._-]","_");return UUID.randomUUID()+"_v"+version+"_"+safe;}
    private void insertVersion(Connection c,long doc,int version,String original,Path target,String user)throws Exception{try(PreparedStatement p=c.prepareStatement("insert into doc_versions(document_id,version,original_file_name,size_bytes,sha256,uploaded_by,stored_path) values(?,?,?,?,?,?,?)")){p.setLong(1,doc);p.setInt(2,version);p.setString(3,original);p.setLong(4,Files.size(target));p.setString(5,sha256(target));p.setString(6,user);p.setString(7,target.toString());p.executeUpdate();}}
    private String sha256(Path p)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(var in=Files.newInputStream(p)){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)md.update(b,0,n);}StringBuilder s=new StringBuilder();for(byte b:md.digest())s.append(String.format("%02x",b));return s.toString();}
}
