package sn.farmerai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FarmerAiApplication {
    public static void main(String[] args) {
        SpringApplication.run(FarmerAiApplication.class, args);
    }
}
