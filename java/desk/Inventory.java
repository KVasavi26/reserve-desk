package desk;
import java.sql.*;
import java.util.*;
public class Inventory extends Service {
    Inventory(String file)throws Exception{
        super(file);
        try(var c=open();var s=c.createStatement()){
            s.execute("create table if not exists stock(sku text primary key, available integer not null check(available>=0))");
            s.execute("create table if not exists decisions(id text primary key, sku text, qty integer, outcome text)");
        }
    }
    Object route(String method,String path,Map<String,String> p)throws Exception {
        if(method.equals("GET")&&path.equals("/stock"))
            try(var c=open()){return query(c,"select * from stock order by sku");}
        if(!method.equals("POST"))throw new NoSuchElementException();
        String sku=sku(p); int quantity=qty(p);
        if(path.equals("/stock"))return write(c->{
            change(c,"insert into stock values(?,?) on conflict(sku) do update set available=available+excluded.available",sku,quantity);
            return Map.of("sku",sku);
        });
        if(!path.equals("/reserve"))throw new NoSuchElementException();
        String id=UUID.fromString(p.getOrDefault("id","")).toString();
        return write(c->{
            var existing=query(c,"select * from decisions where id=?",id);
            if(!existing.isEmpty()){
                var row=existing.get(0);
                if(!sku.equals(row.get("sku"))||quantity!=((Number)row.get("qty")).intValue())
                    throw new IllegalStateException("Key reused for different items");
                return row.get("outcome");
            }
            int updated=change(c,"update stock set available=available-? where sku=? and available>=?",quantity,sku,quantity);
            String outcome=updated==1?"CONFIRMED":"DECLINED";
            change(c,"insert into decisions values(?,?,?,?)",id,sku,quantity,outcome);
            return outcome;
        });
    }
    public static void main(String[] args)throws Exception{
        new Inventory(database("stock")).serve(Integer.parseInt(System.getenv().getOrDefault("PORT","8081")));
    }
}
