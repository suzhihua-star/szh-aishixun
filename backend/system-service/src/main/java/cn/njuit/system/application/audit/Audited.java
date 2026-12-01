package cn.njuit.system.application.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注需要自动审计的方法（AC-20）。
 *
 * <p>实现来源：T044。由 {@link AuditAspect} 在方法成功/失败后各记一条，
 * 事件类型取 value()，对象类型取 objectType()。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {

    /** 事件类型，必须匹配 audit_log.event_type 枚举。 */
    String value();

    /** 对象类型，写进 object_type 便于检索。 */
    String objectType() default "OTHER";
}
