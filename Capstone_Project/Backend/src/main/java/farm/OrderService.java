package farm;

import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @Profile({"default","orders"})
@RequestMapping("/api/orders")
class OrderService {
    final JdbcTemplate db;
    OrderService(JdbcTemplate db){this.db=db;}
    record Line(@NotBlank String id,@Min(1) @Max(1000000) int kg,@NotNull BigDecimal price){}
    record Cart(@NotBlank @Size(max=240) String address,@NotEmpty @Size(max=50) List<@NotNull @Valid Line> items){}
    @PostMapping @Transactional
    List<String> checkout(@RequestAttribute Actor actor,@Valid @RequestBody Cart cart){
        actor.buyer();
        List<String> ids=new ArrayList<>();
        for(Line line:cart.items.stream().sorted(Comparator.comparing(Line::id)).toList()){
            if(db.update("update products set stock=stock-? where id=? and stock>=? and price=?",line.kg,line.id,line.kg,line.price)!=1)
                throw new IllegalArgumentException("Price or stock changed. Review your cart.");
            String id=UUID.randomUUID().toString();
            db.update("""
                insert into purchases(id,buyer,seller,product,title,kg,total,address,stage)
                select ?,?,owner_id,id,title,?,price*?,?,'PENDING' from products where id=?
                """,id,actor.email(),line.kg,line.kg,cart.address,line.id);
            event(db,id,"PENDING");
            ids.add(id);
        }
        return ids;
    }
    static void event(JdbcTemplate db,String id,String stage){
        db.update("insert into events(id,reference_id,message) values(?,?,?)",UUID.randomUUID().toString(),id,stage);
    }
    @GetMapping
    Object history(@RequestAttribute Actor actor){
        String field=actor.kind().equals("FARMER")?"seller":"buyer";
        return db.queryForList("select * from purchases where "+field+"=? order by created desc",actor.email());
    }
    @PostMapping("/{id}/{stage}") @Transactional
    void advance(@RequestAttribute Actor actor,@PathVariable String id,@PathVariable String stage){
        if(stage.equals("CANCELLED")){
            actor.buyer();
            if(db.update("update purchases set stage=? where id=? and buyer=? and stage='PENDING'",stage,id,actor.email())!=1) throw new Denied();
            var row=db.queryForMap("select product,kg from purchases where id=?",id);
            db.update("update products set stock=stock+? where id=?",row.get("kg"),row.get("product"));
        } else {
            actor.farmer();
            String from=Map.of("PACKED","PAID","SHIPPED","PACKED","DELIVERED","SHIPPED").get(stage);
            if(from==null || db.update("update purchases set stage=? where id=? and seller=? and stage=?",stage,id,actor.email(),from)!=1) throw new Denied();
        }
        event(db,id,stage);
    }
}

@RestController @Profile({"default","payments"})
class PaymentService {
    final JdbcTemplate db;
    PaymentService(JdbcTemplate db){this.db=db;}
    @PostMapping("/api/payments/{id}") @Transactional
    void simulate(@RequestAttribute Actor actor,@PathVariable String id){
        actor.buyer();
        if(db.update("update purchases set stage='PAID' where id=? and buyer=? and stage='PENDING'",id,actor.email())!=1) throw new Denied();
        db.update("insert into payments(purchase_id,amount) select id,total from purchases where id=?",id);
        OrderService.event(db,id,"PAID");
    }
}
