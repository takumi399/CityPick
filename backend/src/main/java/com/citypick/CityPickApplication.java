package com.citypick;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.citypick.mapper")
public class CityPickApplication {
    public static void main(String[] args) {
        SpringApplication.run(CityPickApplication.class, args);
    }
}
