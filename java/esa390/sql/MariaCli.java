package esa390.sql;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/** Host-only JDBC console. Processes a single statement at a time, never guest requests. */
public final class MariaCli {
    private static void run(Connection c,String sql) throws SQLException {
        if(sql.isBlank())return;
        try(Statement st=c.createStatement()){
            boolean rows=st.execute(sql);
            while(true){
                if(rows)try(ResultSet rs=st.getResultSet()){
                    int n=rs.getMetaData().getColumnCount();
                    StringJoiner h=new StringJoiner("\t");
                    for(int i=1;i<=n;i++)h.add(rs.getMetaData().getColumnLabel(i));
                    System.out.println(h);
                    while(rs.next()){
                        StringJoiner row=new StringJoiner("\t");
                        for(int i=1;i<=n;i++) row.add(Objects.toString(rs.getString(i),"NULL"));
                        System.out.println(row);
                    }
                } else if(st.getUpdateCount()<0)break;
                else System.out.println("Query OK, "+st.getUpdateCount()+" row(s) affected");
                rows=st.getMoreResults();
            }
        }
    }

    /** Split ordinary SQL scripts without splitting literals, identifiers or comments. */
    private static void shell(Connection c,BufferedReader input,boolean interactive) throws Exception {
        StringBuilder q=new StringBuilder(); char quote=0;boolean comment=false;
        for(;;){
            if(interactive){System.out.print(q.isEmpty()?"MariaDB> ":"      -> ");System.out.flush();}
            String line=input.readLine();
            if(line==null)break;
            if(quote==0&&!comment&&q.isEmpty()&&line.trim().matches("(?i)(quit|exit|\\\\q);?"))return;
            for(int i=0;i<line.length();i++){
                char a=line.charAt(i),b=i+1<line.length()?line.charAt(i+1):0;
                if(comment){if(a=='*'&&b=='/'){comment=false;i++;}continue;}
                if(quote!=0){
                    q.append(a);
                    if((a=='\\'||a==quote&&b==quote)&&b!=0)q.append(line.charAt(++i));
                    else if(a==quote)quote=0;
                }else if(a=='#'||a=='-'&&b=='-'&&(i+2==line.length()||Character.isWhitespace(line.charAt(i+2))))break;
                else if(a=='/'&&b=='*'){comment=true;i++;q.append(' ');}
                else if(a==';'){
                    String sql=q.toString().trim();q.setLength(0);
                    try{run(c,sql);}catch(SQLException e){if(!interactive)throw e;error(e);}
                }else{if(a=='\''||a=='"'||a=='`')quote=a;q.append(a);}
            }
            if(q.toString().isBlank())q.setLength(0);else q.append('\n');
        }
        if(comment||quote!=0)throw new IOException("Incomplete statement");
        run(c,q.toString().trim());
    }
    private static void error(SQLException e){System.err.printf("ERROR %d (%s) %s%n",e.getErrorCode(),e.getSQLState(),e.getMessage());}
    /** Create a fresh host configuration. Never rewrite a live allow-list or save passwords. */
    private static void define(String[] a)throws Exception {
        if(a.length!=7)throw new IOException("--define FILE ALIAS URL DBUSER PASSWORD_ENV GUESTS");
        String alias=a[2].toUpperCase(Locale.ROOT);
        if(!alias.matches("[A-Z][A-Z0-9_]{0,31}")||Connections.Endpoint.parse(a[3]).database().isEmpty()
            || !a[4].matches("[a-zA-Z0-9_.-]+")||!a[5].matches("ESA390_DB_[A-Z0-9_]+")
            || !a[6].matches("[A-Za-z0-9@#$]+(?:/[A-Za-z0-9@#$]+)?(?:,[A-Za-z0-9@#$]+(?:/[A-Za-z0-9@#$]+)?)*"))
            throw new IOException("Invalid alias, database, account, credential variable or allow-list");
        var entries=List.of(alias+".url="+a[3],alias+".user="+a[4],alias+".passwordEnv="+a[5],alias+".users="+a[6]);
        java.nio.file.Files.write(java.nio.file.Path.of(a[1]),entries,StandardCharsets.UTF_8,java.nio.file.StandardOpenOption.CREATE_NEW);
        System.out.println("Created "+a[1]+" for "+alias);
    }

    public static void main(String[] args) {
        try{
            if(args.length>0&&args[0].equals("--define")){define(args);return;}
            String url=null,host="127.0.0.1",db="",user="",sql=null;int port=3306;boolean prompt=false;
            for(int i=0;i<args.length;i++)switch(args[i]){
                case "--url" ->url=args[++i];case "-h","--host" ->host=args[++i];case "-P","--port" ->port=Integer.parseInt(args[++i]);
                case "-u","--user" ->user=args[++i];case "-p","--password" ->prompt=true;
                case "-e","--execute" ->sql=args[++i];case "-D","--database" ->db=args[++i];
                case "--help" ->{System.out.println("mariadb.sh [--url jdbc:mariadb://host:port/db] [-h host] [-P port] -u user [-p] [database] [-e SQL]\nmariadb.sh --define FILE ALIAS URL DBUSER PASSWORD_ENV GUESTS");return;}
                default ->{if(args[i].startsWith("-")||!db.isEmpty())throw new IOException("Invalid option");db=args[i];}
            }
            String pass=System.getenv("ESA390_SQL_PASSWORD");
            if(prompt||pass==null){
                if(System.console()==null)throw new IOException("Set ESA390_SQL_PASSWORD for batch use");
                char[] raw=System.console().readPassword("Password: ");
                if(raw==null)return;pass=new String(raw);Arrays.fill(raw,'\0');
            }
            var target=url==null?new Connections.Endpoint(host,port,db):Connections.Endpoint.parse(url);
            try(Connection c=target.connect(user,pass)){
                shell(c,new BufferedReader(sql==null?new InputStreamReader(System.in,StandardCharsets.UTF_8):new StringReader(sql)),sql==null&&System.console()!=null);
            }
        }catch(SQLException e){error(e);System.exit(1);}
        catch(Exception e){System.err.println("MariaDB CLI: "+e.getMessage());System.exit(2);}
    }
}
