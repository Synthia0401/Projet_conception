package fr.cytech.philosophes.philosopher;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"philosopher.auto-start=false", "philosopher.mode=SPOILED"})
class PhilosopherApplicationTests {

    @Test
    void contextLoads() {
    }
}
