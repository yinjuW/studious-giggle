package org.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Spring Boot 启动类；{@link org.springframework.scheduling.annotation.EnableScheduling} 开启定时任务（如释放过期锁座）。
 */
@EnableScheduling
@SpringBootApplication
public class FlightReservationApplication {
    public static void main(String[] args) {
        SpringApplication.run(FlightReservationApplication.class, args);
    }
}

