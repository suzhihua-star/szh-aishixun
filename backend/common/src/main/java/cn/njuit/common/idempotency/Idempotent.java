package cn.njuit.common.idempotency;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 幂等标记：同一幂等键在有效期内只允许成功执行一次。
 *
 * <p>实现来源：T002 / plan.md#4 事务表（幂等键）、spec.md INV-08。
 *
 * <p>约定：{@code key} 支持 SpEL，例如 {@code "#fileHash"}；留空时取请求头
 * {@code Idempotency-Key}。键的落库与比较由各服务的幂等拦截器实现。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /** 幂等键表达式；留空表示读请求头。 */
    String key() default "";

    /** 结果保留秒数，超时后允许重放。 */
    int ttlSeconds() default 600;
}
