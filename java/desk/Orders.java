package desk;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
public class Orders extends Service {
    final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final URI inventory;
    Orders(String file,URI target)throws Exception{
        super(file);inventory=target.resolve("/reserve");
        try(var c=open();var s=c.createStatement()){
            s.execute("create table if not exists orders(id text primary key, sku text, qty integer,status text,attempts integer default 0,next_try integer default 0)");
        }
    }
    Object route(String method,String path,Map<String,String> p)throws Exception {
        if(!path.equals("/orders"))throw new NoSuchElementException();
        if(method.equals("GET"))try(var c=open()){return query(c,"select * from orders order by rowid desc limit 200");}
        if(!method.equals("POST"))throw new NoSuchElementException();
        String id=UUID.fromString(p.getOrDefault("id","")).toString(),sku=sku(p);int quantity=qty(p);
        return write(c->{
            change(c,"insert or ignore into orders(id,sku,qty,status) values(?,?,?,'PENDING')",id,sku,quantity);
            var row=query(c,"select * from orders where id=?",id).get(0);
            if(!sku.equals(row.get("sku"))||quantity!=((Number)row.get("qty")).intValue())throw new IllegalStateException("Order key already in use");
            return row;
        });
    }
    void reconcile()throws Exception{
        List<Map<String,Object>> pending;
        try(var c=open()){pending=query(c,"select * from orders where status='PENDING' and next_try<=unixepoch() order by next_try,rowid limit 20");}
        for(var row:pending){
            String body="id="+row.get("id")+"&sku="+row.get("sku")+"&qty="+row.get("qty");
            String result="PENDING";
            try{
                var response=client.send(HttpRequest.newBuilder(inventory).timeout(Duration.ofSeconds(3))
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
                if(response.statusCode()==200){
                    if(response.body().equals(Json.encode("CONFIRMED")))result="CONFIRMED";
                    if(response.body().equals(Json.encode("DECLINED")))result="DECLINED";
                }
            }catch(java.io.IOException unavailable){/* Retry the same reservation ID after backoff. */}
            try(var c=open()){
                change(c,"update orders set status=?,attempts=attempts+1,next_try=unixepoch()+min(60,2*(1<<min(attempts,5))) where id=? and status='PENDING'",result,row.get("id"));
            }
        }
    }
    public static void main(String[] args)throws Exception{
        var app=new Orders(database("orders"),URI.create(System.getenv().getOrDefault("INVENTORY_URL","http://localhost:8081")));
        Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(()->{
            try{app.reconcile();}catch(Exception e){System.err.println("Reconciliation deferred: "+e.getClass().getSimpleName());}
        },0,1,TimeUnit.SECONDS);
        app.serve(Integer.parseInt(System.getenv().getOrDefault("PORT","8082")));
    }
}
