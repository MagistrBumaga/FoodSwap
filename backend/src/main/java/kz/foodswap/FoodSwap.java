package kz.foodswap;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class FoodSwap {
  public static void main(String[] args) {
    SpringApplication.run(FoodSwap.class, args);
  }
}
