package cn.njuit.system.application.audit;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 审计切面（AC-20）。
 *
 * <p>实现来源：T044。被 {@link Audited} 标注的方法无论成功失败都留痕；
 * 失败时异常继续向上抛，审计失败则抛 {@link AuditUnavailableException}。
 */
@Aspect
@Component
public class AuditAspect {

    private final AuditService auditService;

    public AuditAspect(AuditService auditService) {
        this.auditService = auditService;
    }

    @Around("@annotation(audited)")
    public Object around(ProceedingJoinPoint joinPoint, Audited audited) throws Throwable {
        String objectId = joinPoint.getSignature().toShortString();
        try {
            Object result = joinPoint.proceed();
            auditService.record(audited.value(), "SUCCESS", null, "SYSTEM",
                    audited.objectType(), objectId, "{}");
            return result;
        } catch (Throwable ex) {
            auditService.record(audited.value(), "FAILED", null, "SYSTEM",
                    audited.objectType(), objectId,
                    "{\"error\":\"" + ex.getClass().getSimpleName() + "\"}");
            throw ex;
        }
    }
}
