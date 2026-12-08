package com.kongyun.tracememobackend.annoation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)//运行时注解
public @interface AuthCheck {
    /**
     * 必须有该角色
     * @return
     */
    String mustRole() default "";
}
