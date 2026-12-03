package desk;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

abstract class Service {
    final String url;
    Service(String file){url="jdbc:sqlite:"+file;}
    Connection open() throws SQLException {
        var c=DriverManager.getConnection(url);
        try(var s=c.createStatement()){s.execute("pragma busy_timeout=5000");}
        return c;
    }
    static int change(Connection c,String sql,Object... values) throws SQLException {
        try(var p=c.prepareStatement(sql)){
            for(int i=0;i<values.length;i++)p.setObject(i+1,values[i]);
            return p.executeUpdate();
        }
    }
    static List<Map<String,Object>> query(Connection c,String sql,Object... args)throws SQLException {
        try(var p=c.prepareStatement(sql)){
            for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);
            try(var r=p.executeQuery()){
                var rows=new ArrayList<Map<String,Object>>();
                while(r.next()){
                    var row=new LinkedHashMap<String,Object>();
                    for(int i=1;i<=r.getMetaData().getColumnCount();i++)row.put(r.getMetaData().getColumnLabel(i),r.getObject(i));
                    rows.add(row);
                }
                return rows;
            }
        }
    }
    interface Work {Object run(Connection c)throws Exception;}
    Object write(Work task)throws Exception {
        try(var c=open();var s=c.createStatement()){
            s.execute("begin immediate");
            try{var result=task.run(c);s.execute("commit");return result;}
            catch(Exception e){s.execute("rollback");throw e;}
        }
    }
    static String sku(Map<String,String> p){
        var sku=p.getOrDefault("sku","").strip().toUpperCase(Locale.ROOT);
        if(!sku.matches("[A-Z0-9_-]{1,32}"))throw new IllegalArgumentException("Invalid SKU");return sku;
    }
    static int qty(Map<String,String> p){
        int n=Integer.parseInt(p.getOrDefault("qty","0"));
        if(n<1||n>100000)throw new IllegalArgumentException("Quantity must be 1–100000");return n;
    }
    abstract Object route(String method,String path,Map<String,String> p)throws Exception;
    void serve(int port)throws Exception {
        var server=HttpServer.create(new InetSocketAddress(port),32);
        server.createContext("/",x->{
            int code=200;Object result;
            try{
                Map<String,String> params=new HashMap<>();
                var body=x.getRequestBody().readNBytes(4097);
                if(body.length>4096)throw new IllegalArgumentException("Oversized request");
                for(String pair:new String(body,UTF_8).split("&")){
                    var kv=pair.split("=",2);
                    if(kv.length==2)params.put(kv[0],URLDecoder.decode(kv[1],UTF_8));
                }
                result=route(x.getRequestMethod(),x.getRequestURI().getPath(),params);
            }catch(IllegalArgumentException e){code=400;result=Map.of("error","Invalid input");}
            catch(IllegalStateException e){code=409;result=Map.of("error",e.getMessage());}
            catch(NoSuchElementException e){code=404;result=Map.of("error","Unknown endpoint");}
            catch(Exception e){code=503;result=Map.of("error","Service unavailable");}
            byte[] bytes=Json.encode(result).getBytes(UTF_8);
            x.getResponseHeaders().set("Content-Type","application/json");
            x.sendResponseHeaders(code,bytes.length);x.getResponseBody().write(bytes);x.close();
        });
        server.setExecutor(Executors.newFixedThreadPool(6));server.start();
    }
    static String database(String name)throws Exception {
        Path dir=Path.of(System.getenv().getOrDefault("DATA_DIR","data"));
        Files.createDirectories(dir);return dir.resolve(name+".db").toString();
    }
}
