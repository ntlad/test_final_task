import ru.mts.itmo.finalwork.TestSupport;
import ru.mts.itmo.finalwork.App;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;

public class DbResearch {
    static Map<String,Object> insert(Connection c,String label,String id,Integer quantity,String status,String expected) throws Exception {
        String actual="OK";
        try(PreparedStatement p=c.prepareStatement("INSERT INTO orders (id,owner,title,quantity,total_rub,status) VALUES (?,?,?,?,?,?)")) {
            p.setString(1,id);p.setString(2,"alice");p.setString(3,"Проверка SQL");
            if(quantity==null)p.setNull(4,Types.INTEGER);else p.setInt(4,quantity);
            p.setInt(5,1000);p.setString(6,status);
            try{p.executeUpdate();}catch(SQLException e){actual=e.getSQLState();}
        }
        if(!actual.equals(expected))throw new AssertionError(label+": "+actual+" != "+expected);
        return new LinkedHashMap<>(Map.of("time_utc",Instant.now().toString(),"check",label,"quantity",String.valueOf(quantity),"status_value",status,"expected",expected,"actual",actual));
    }
    public static void main(String[] args) throws Exception {
        List<Map<String,Object>> checks=new ArrayList<>();
        try(TestSupport t=new TestSupport();Connection c=t.app.database().connection()) {
            String id=UUID.randomUUID().toString();
            checks.add(insert(c,"Нижняя допустимая граница",id,1,"NEW","OK"));
            checks.add(insert(c,"Верхняя допустимая граница",UUID.randomUUID().toString(),5,"CANCELLED","OK"));
            checks.add(insert(c,"Уникальность ID",id,1,"NEW","23505"));
            for(int q:new int[]{-1,0,6})checks.add(insert(c,"Недопустимое количество "+q,UUID.randomUUID().toString(),q,"NEW","23513"));
            checks.add(insert(c,"Количество NULL",UUID.randomUUID().toString(),null,"NEW","23502"));
            checks.add(insert(c,"Недопустимый статус",UUID.randomUUID().toString(),1,"PAID","23513"));
            try(PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM orders");ResultSet r=p.executeQuery()) {
                if(!r.next()||r.getInt(1)!=2)throw new AssertionError("Rejected inserts changed row count");
                checks.add(new LinkedHashMap<>(Map.of("time_utc",Instant.now().toString(),"check","Итоговое количество строк","actual",r.getInt(1),"expected",2)));
            }
        }
        App.JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[0],"db-results.json").toFile(),checks);
        System.out.println("H2 constraints checked: "+checks.size()+" observations; all expected SQLStates matched.");
    }
}
