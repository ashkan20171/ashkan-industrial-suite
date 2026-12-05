module com.ashkan.industrial {
    requires javafx.controls;
    requires java.sql;
    requires java.net.http;
    requires java.desktop;
    requires jdk.httpserver;
    requires org.xerial.sqlitejdbc;
    requires jbcrypt;
    exports com.ashkan.industrial;
    exports com.ashkan.industrial.notifications;
    exports com.ashkan.industrial.api;
}
