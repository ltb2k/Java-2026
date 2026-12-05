package vn.edu.mushroom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MushroomApplication {

    public static void main(String[] args) {
        SpringApplication.run(MushroomApplication.class, args);
    }
}
