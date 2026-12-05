package com.ashkan.industrial.backup;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;

import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

/** Local SQLite backup/restore service with retention and integrity validation. */
public final class BackupRepository {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private final SecurityContext security;

    public record BackupInfo(Path path, String fileName, long size, LocalDateTime modified, String sha256) {}

    public BackupRepository(SecurityContext security) { this.security = security; }

    public Path backupDirectory() throws IOException {
        Path dir = Database.databasePath().getParent().resolve("backups").toAbsolutePath().normalize();
        Files.createDirectories(dir);
        return dir;
    }

    public BackupInfo createBackup(String reason) throws Exception {
        requireManage();
        Database.checkpoint();
        Path source = Database.databasePath();
        if (!Files.exists(source)) throw new IOException("Database file not found: " + source);
        Path dir = backupDirectory();
        String suffix = reason == null || reason.isBlank() ? "manual" : sanitize(reason);
        Path target = dir.resolve("ashkan-industrial-" + LocalDateTime.now().format(FILE_TIME) + "-" + suffix + ".db");
        Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
        if (!integrityOk(target)) { Files.deleteIfExists(target); throw new SQLException("Backup integrity check failed"); }
        retain(20);
        return info(target);
    }

    public List<BackupInfo> backups() throws Exception {
        requireView();
        Path dir=backupDirectory();
        List<BackupInfo> out=new ArrayList<>();
        try(var stream=Files.list(dir)) {
            stream.filter(p->p.getFileName().toString().endsWith(".db"))
                  .sorted(Comparator.comparingLong(this::modified).reversed())
                  .forEach(p->{try{out.add(info(p));}catch(Exception ignored){}});
        }
        return out;
    }

    public void restore(Path backup) throws Exception {
        requireManage();
        if (backup==null || !Files.exists(backup)) throw new IOException("Backup file not found");
        if (!backup.toAbsolutePath().normalize().startsWith(backupDirectory().toAbsolutePath().normalize())) throw new SecurityException("Invalid backup location");
        if (!integrityOk(backup)) throw new SQLException("Selected backup failed SQLite integrity check");
        Path source=Database.databasePath();
        Database.checkpoint();
        Path safety=backupDirectory().resolve("pre-restore-"+LocalDateTime.now().format(FILE_TIME)+".db");
        if(Files.exists(source)) Files.copy(source,safety,StandardCopyOption.REPLACE_EXISTING);
        Files.copy(backup,source,StandardCopyOption.REPLACE_EXISTING);
        Files.deleteIfExists(Path.of(source+"-wal"));
        Files.deleteIfExists(Path.of(source+"-shm"));
        if(!integrityOk(source)) {
            Files.copy(safety,source,StandardCopyOption.REPLACE_EXISTING);
            throw new SQLException("Restored database failed integrity check; safety copy restored");
        }
        retain(20);
    }

    public boolean integrityOk(Path file) throws Exception {
        String url="jdbc:sqlite:"+file.toAbsolutePath().normalize();
        try(var c=java.sql.DriverManager.getConnection(url);var st=c.createStatement();var rs=st.executeQuery("PRAGMA integrity_check")){
            return rs.next() && "ok".equalsIgnoreCase(rs.getString(1));
        }
    }

    private BackupInfo info(Path p) throws Exception {
        return new BackupInfo(p,p.getFileName().toString(),Files.size(p),LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(),java.time.ZoneId.systemDefault()),sha256(p));
    }
    private String sha256(Path p) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(var in=Files.newInputStream(p)){byte[] b=new byte[8192];int n;while((n=in.read(b))>0)md.update(b,0,n);}
        return HexFormat.of().formatHex(md.digest());
    }
    private long modified(Path p){try{return Files.getLastModifiedTime(p).toMillis();}catch(IOException e){return 0;}}
    private void retain(int keep) throws IOException {
        Path dir=backupDirectory();
        List<Path> files;
        try(var stream=Files.list(dir)){files=stream.filter(p->p.getFileName().toString().endsWith(".db")).sorted(Comparator.comparingLong(this::modified).reversed()).toList();}
        for(int i=keep;i<files.size();i++) Files.deleteIfExists(files.get(i));
    }
    private String sanitize(String x){return x.replaceAll("[^A-Za-z0-9_-]","-");}
    private void requireView(){if(!security.can("BACKUP_VIEW"))throw new SecurityException("Backup view permission required");}
    private void requireManage(){if(!security.can("BACKUP_MANAGE"))throw new SecurityException("Backup management permission required");}
}
