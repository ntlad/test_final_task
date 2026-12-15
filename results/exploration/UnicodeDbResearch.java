import ru.mts.itmo.finalwork.TestSupport;
import ru.mts.itmo.finalwork.App;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public class UnicodeDbResearch {
    public static void main(String[] args)throws Exception {
        List<Map<String,Object>> checks=new ArrayList<>();
        try(TestSupport t=new TestSupport();Connection c=t.app.database().connection()) {
            for(int count:new int[]{40,41,80}) {
                String title="😀".repeat(count),id=UUID.randomUUID().toString(),state="OK";
                try(PreparedStatement p=c.prepareStatement("INSERT INTO orders (id,owner,title,quantity,total_rub,status) VALUES (?,?,?,?,?,?)")) {
                    p.setString(1,id);p.setString(2,"alice");p.setString(3,title);p.setInt(4,1);p.setInt(5,1000);p.setString(6,"NEW");
                    try{p.executeUpdate();}catch(SQLException e){state=e.getSQLState();}
                }
                Map<String,Object> value=new LinkedHashMap<>();value.put("time_utc",Instant.now().toString());
                value.put("emoji_count",count);value.put("java_utf16_length",title.length());value.put("sql_result",state);
                if(state.equals("OK"))try(PreparedStatement p=c.prepareStatement("SELECT CHAR_LENGTH(title) FROM orders WHERE id=?")) {
                    p.setString(1,id);try(ResultSet r=p.executeQuery()){r.next();value.put("sql_char_length",r.getLong(1));}
                }
                checks.add(value);
            }
        }
        App.JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[0],"unicode-db-results.json").toFile(),checks);
        System.out.println(App.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(checks));
    }
}
