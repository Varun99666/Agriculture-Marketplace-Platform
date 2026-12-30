package farm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import com.fasterxml.jackson.databind.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:test;MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
class MarketTest {
    @Autowired MockMvc mvc;
    @Autowired LocalDelivery delivery;
    JsonNode call(String jwt,String method,String path,String body,int code) throws Exception {
        var response=mvc.perform(request(org.springframework.http.HttpMethod.valueOf(method),"/api/"+path)
            .header("Authorization","Bearer "+jwt).contentType("application/json").content(body))
            .andExpect(status().is(code)).andReturn().getResponse();
        return new ObjectMapper().readTree(response.getContentAsByteArray());
    }
    String signup(String role) throws Exception {
        return call("","POST","auth/register","""
            {"name":"Test","email":"%s@example.org","kind":"%s","password":"longtestpass"}
            """.formatted(role,role),200).get("token").asText();
    }
    @Test void market() throws Exception {
        call("invalid","GET","orders","",401);
        String f=signup("FARMER"),b=signup("RETAILER");
        call(f,"PUT","farmers","""
            {"farm":"River Farm","location":"Guntur"}
            """,200);
        String p=call(f,"POST","products","""
            {"title":"Organic rice","category":"Rice","price":60,"stock":100}
            """,200).get("id").asText();
        String cart="""
            {"address":"Main Road","items":[{"id":"%s","price":60,"kg":50}]}
            """.formatted(p);
        call(b,"POST","orders",cart.replace("50","101"),409);
        String id=call(b,"POST","orders",cart,200).get(0).asText();
        assertEquals(50,call("","GET","products?q=rice","",200).get(0).get("stock").asInt());
        call(b,"POST","payments/"+id,"",200);
        call(b,"POST","payments/"+id,"",403);
        call(b,"POST","orders/"+id+"/PACKED","",403);
        for(String step:new String[]{"PACKED","SHIPPED","DELIVERED"}) call(f,"POST","orders/"+id+"/"+step,"",200);
        var order=call(b,"GET","orders","",200).get(0);
        assertEquals("DELIVERED",order.get("stage").asText());
        assertEquals(3000,order.get("total").asInt());
        delivery.local();
        assertEquals(5,call(f,"GET","notifications","",200).size());
    }
}
