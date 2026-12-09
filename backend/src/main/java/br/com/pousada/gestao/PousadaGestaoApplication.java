package br.com.pousada.gestao;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class PousadaGestaoApplication {

    public static void main(String[] args) {
        SpringApplication.run(PousadaGestaoApplication.class, args);
    }
}
