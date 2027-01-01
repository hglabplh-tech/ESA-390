package esa390.sql;

import java.nio.file.*;
import java.util.*;
import java.sql.*;
import java.io.*;

/** The host owns the endpoint and credentials. Guests supply only a logical name. */
public final class Connections {
    private Connections() {}
    /** Parse only endpoint and catalog. Do not accept credentials or driver flags in URLs. */
    public record Endpoint(String host,int port,String database) {
        public static Endpoint parse(String url) throws SQLException {
            if(url.matches("jdbc:mariadb://[A-Za-z0-9._-]+(?::[0-9]+)?"))url+="/";
            var m=java.util.regex.Pattern.compile("jdbc:mariadb://([a-zA-Z0-9._-]+)(?::([0-9]{1,5}))?/([a-zA-Z0-9_]*)").matcher(url);
            if(!m.matches() || (m.group(2)!=null && (Integer.parseInt(m.group(2))<1 || Integer.parseInt(m.group(2))>65535)))throw new SQLException("Expected jdbc:mariadb://host:port/database","08001");
            return new Endpoint(m.group(1),m.group(2)==null?3306:Integer.parseInt(m.group(2)),m.group(3));
        }
        public Connection connect(String user,String password) throws SQLException {
            return open(host,port,database,user,password);
        }
    }
    public static Connection open(String host,int port,String database,String user,String password) throws SQLException {
        if (!host.matches("[A-Za-z0-9._-]+") || port<1 || port>65535 ||
            !database.matches("[A-Za-z0-9_]{0,64}") || user.isBlank())
            throw new SQLException("Invalid MariaDB endpoint or user","08001");
        Properties p=new Properties();
        p.setProperty("user",user);
        p.setProperty("password",password);
        p.setProperty("allowLocalInfile","false");
        p.setProperty("allowMultiQueries","false");
        p.setProperty("connectTimeout","5000");
        p.setProperty("socketTimeout","30000");
        p.setProperty("useServerPrepStmts","true");
        p.setProperty("sslMode",Set.of("127.0.0.1","localhost").contains(host)?"disable":"verify-full");
        return DriverManager.getConnection("jdbc:mariadb://"+host+":"+port+"/"+database,p);
    }

    /** Recheck the guest allow-list for each connection. No privileged default. */
    static Connection guest(String alias,String uid) throws SQLException {
        if (uid==null || uid.isBlank() || !alias.matches("[A-Z][A-Z0-9_]{0,31}"))
            throw new SQLException("Database access denied","42501");
        String path=System.getenv("ESA390_SQL_CONFIG");
        if(path==null) throw new SQLException("SQL configuration unavailable","08001");
        Properties p=new Properties();
        try(Reader in=Files.newBufferedReader(Path.of(path))) {p.load(in);}
        catch(IOException e){throw new SQLException("SQL configuration unavailable","08001");}
        String key=alias+".";
        if(Arrays.stream(p.getProperty(key+"users","").split(",")).noneMatch(s->s.trim().equalsIgnoreCase(uid)))
            throw new SQLException("Database access denied","42501");
        String env=p.getProperty(key+"passwordEnv","");
        if(!env.matches("ESA390_DB_[A-Z0-9_]+") || System.getenv(env)==null)
            throw new SQLException("Database credential unavailable","28000");
        Endpoint target=Endpoint.parse(p.getProperty(key+"url",""));
        if(target.database().isBlank())throw new SQLException("Missing database","08001");
        Connection c=target.connect(p.getProperty(key+"user",""),System.getenv(env));
        try { c.setAutoCommit(false); return c; }
        catch(SQLException e) {c.close();throw e;}
    }
}
