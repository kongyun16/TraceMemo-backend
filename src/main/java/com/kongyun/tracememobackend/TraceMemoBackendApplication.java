package com.kongyun.tracememobackend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@SpringBootApplication
@EnableAspectJAutoProxy(exposeProxy = true)//代理对象访问
public class TraceMemoBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(TraceMemoBackendApplication.class, args);
    }

}
