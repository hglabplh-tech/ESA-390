package esa390.sql;

import java.sql.*;
import java.util.*;

/** One authenticated CMS EXEC owns one interactive MariaDB session. */
public final class MariaAdmin implements AutoCloseable {
    private Connection db;

    /** This connection is deliberately separate from the DSNREXX alias list. */
    private static String setting(String name) throws SQLException {
        String value=System.getenv(name);
        if(value==null || value.isBlank()) throw new SQLException("MariaDB administration disabled","42501");
        return value;
    }

    /** Preserve SQL spelling and database session state between REXX requests. */
    public List<String> issue(String text) throws SQLException {
        String cmd=text.trim();
        if(cmd.equalsIgnoreCase("CONNECT")){
            if(db!=null)throw new SQLException("Already connected","08002");
            if(!"MAIN".equals(setting("ESA390_MARIA_ADMIN")))throw new SQLException("Disabled","42501");
            var endpoint=Connections.Endpoint.parse(setting("ESA390_MARIA_URL"));
            db=endpoint.connect(setting("ESA390_MARIA_USER"),setting("ESA390_MARIA_SECRET"));
            return List.of("MariaDB connected");
        }
        if(cmd.equalsIgnoreCase("DISCONNECT")){close();return List.of("Disconnected");}
        if(db==null)throw new SQLException("CONNECT required","08003");
        if(cmd.length()>65536)throw new SQLException("Statement too large","54000");
        List<String> lines=new ArrayList<>();
        int total=0;
        try(Statement st=db.createStatement()){
            st.setMaxRows(1001);
            st.setQueryTimeout(120);
            boolean rows=st.execute(cmd);
            while(true){
                if(rows)try(ResultSet rs=st.getResultSet()){
                    var meta=rs.getMetaData();
                    int cols=meta.getColumnCount();
                    StringJoiner headers=new StringJoiner(" | ");
                    for(int i=1;i<=cols;i++)headers.add(meta.getColumnLabel(i));
                    lines.add(headers.toString());
                    for(int row=0;rs.next();row++){
                        if(row>=1000){lines.add("Result truncated. Use LIMIT and OFFSET.");break;}
                        StringJoiner values=new StringJoiner(" | ");
                        for(int i=1;i<=cols;i++)values.add(Objects.toString(rs.getString(i),"NULL"));
                        total+=values.length();
                        if(total>262144){lines.add("Output truncated. Select smaller columns.");return lines;}
                        lines.add(values.toString());
                    }
                } else {
                    if(st.getUpdateCount()<0)break;
                    lines.add("OK affected="+st.getUpdateCount());
                }
                rows=st.getMoreResults();
            }
        }
        return lines;
    }

    /** Closing the physical session also releases locks and unfinished transactions. */
    @Override public void close() throws SQLException {
        if(db!=null)try{db.close();}finally{db=null;}
    }
}
