package farm;

import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @Profile({"default","farmers"})
class FarmerService {
    final JdbcTemplate db;
    FarmerService(JdbcTemplate db){this.db=db;}
    record Farm(@NotBlank @Size(max=100) String farm,@NotBlank @Size(max=100) String location){}
    @GetMapping("/api/farmers")
    Object profile(@RequestAttribute Actor actor){
        actor.farmer();
        return db.queryForList("select farm,location from farms where owner_id=?",actor.email());
    }
    @PutMapping("/api/farmers")
    void save(@RequestAttribute Actor actor,@Valid @RequestBody Farm f){
        actor.farmer();
        db.update("insert into farms values(?,?,?) on duplicate key update farm=?,location=?",actor.email(),f.farm,f.location,f.farm,f.location);
    }
}

@RestController @Profile({"default","products"})
@RequestMapping("/api/products")
class ProductService {
    final JdbcTemplate db;
    ProductService(JdbcTemplate db){this.db=db;}
    record Product(@NotBlank @Size(max=100) String title,
        @NotNull @Pattern(regexp="Rice|Wheat|Vegetables|Fruits|Pulses|Other") String category,
        @NotNull @Positive @Digits(integer=8,fraction=2) BigDecimal price,@Min(0) @Max(1000000) int stock){}
    @GetMapping
    Object search(@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String category,
                  @RequestParam(defaultValue="") String location,@RequestParam(defaultValue="99999999.99") BigDecimal max){
        return db.queryForList("""
            select id,title,category,price,stock,farm,location from products join farms on products.owner_id=farms.owner_id
            where lower(title) like lower(?) and (?='' or category=?) and lower(location) like lower(?) and price<=?
            order by title
            ""","%"+q+"%",category,category,"%"+location+"%",max);
    }
    @GetMapping("/mine")
    Object mine(@RequestAttribute Actor actor){
        actor.farmer();
        return db.queryForList("select * from products where owner_id=? order by title",actor.email());
    }
    @PostMapping
    Object create(@RequestAttribute Actor actor,@Valid @RequestBody Product p){
        actor.farmer();
        if(db.queryForList("select farm from farms where owner_id=?",actor.email()).isEmpty())
            throw new IllegalArgumentException("Save your farm profile first");
        String id=UUID.randomUUID().toString();
        db.update("insert into products values(?,?,?,?,?,?)",id,actor.email(),p.title,p.category,p.price,p.stock);
        return Map.of("id",id);
    }
    @PutMapping("/{id}")
    void price(@RequestAttribute Actor actor,@PathVariable String id,@Valid @RequestBody Product p){
        actor.farmer();
        if(db.update("update products set title=?,category=?,price=? where id=? and owner_id=?",p.title,p.category,p.price,id,actor.email())!=1) throw new Denied();
    }
}

@RestController @Profile({"default","inventory"})
class InventoryService {
    final JdbcTemplate db;
    InventoryService(JdbcTemplate db){this.db=db;}
    record Stock(@Min(0) @Max(1000000) int stock,@NotNull Integer previous){}
    @PutMapping("/api/inventory/{id}")
    void update(@RequestAttribute Actor actor,@PathVariable String id,@Valid @RequestBody Stock s){
        actor.farmer();
        if(db.update("update products set stock=? where id=? and owner_id=? and stock=?",s.stock,id,actor.email(),s.previous)!=1)
            throw new IllegalArgumentException("Stock changed or listing unavailable. Refresh and retry.");
    }
}
