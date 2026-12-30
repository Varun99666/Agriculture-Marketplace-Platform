package farm;

import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@RestController @Profile({"default","notifications"})
class NotificationService {
    final JdbcTemplate db;
    NotificationService(JdbcTemplate db){this.db=db;}
    @GetMapping("/api/notifications")
    Object inbox(@RequestAttribute Actor actor){
        return db.queryForList("""
            select n.id,n.message,p.title,n.reference_id,n.created from notices n
            join purchases p on p.id=n.reference_id where p.seller=? or p.buyer=?
            order by n.created desc limit 50
            """,actor.email(),actor.email());
    }
    void record(String id){
        db.update("""
            insert into notices(id,reference_id,message,created)
            select id,reference_id,message,created from events where id=?
            on duplicate key update message=notices.message
            """,id);
    }
}

@Component @Profile("default")
class LocalDelivery {
    final NotificationService inbox;
    final JdbcTemplate db;
    LocalDelivery(NotificationService inbox,JdbcTemplate db){this.inbox=inbox;this.db=db;}
    @Scheduled(fixedDelay=1500)
    void local(){
        for(String id:db.queryForList("select id from events where sent=false limit 100",String.class)){
            inbox.record(id);
            db.update("update events set sent=true where id=?",id);
        }
    }
}

@Component @Profile({"orders","payments"})
class Publisher {
    final JdbcTemplate db;
    final KafkaTemplate<String,String> kafka;
    Publisher(JdbcTemplate db,KafkaTemplate<String,String> kafka){this.db=db; this.kafka=kafka;}
    @Scheduled(fixedDelay=2000) @Transactional
    public void publish() throws Exception {
        for(var row:db.queryForList("select id,reference_id from events where sent=false order by created limit 50 for update skip locked")){
            String id=(String)row.get("id");
            kafka.send("order-events",(String)row.get("reference_id"),id).get();
            db.update("update events set sent=true where id=?",id);
        }
    }
}

@Component @Profile("notifications")
class Listener {
    final NotificationService inbox;
    Listener(NotificationService inbox){this.inbox=inbox;}
    @KafkaListener(topics="order-events",groupId="fieldcart")
    void consume(String id){inbox.record(id);}
}
