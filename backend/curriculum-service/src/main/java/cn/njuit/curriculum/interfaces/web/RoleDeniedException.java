package cn.njuit.curriculum.interfaces.web;

/**
 * 角色不足（AC-29），由 CurriculumExceptionHandler 映射为 403 ROLE_DENIED。
 */
public class RoleDeniedException extends RuntimeException {

    public RoleDeniedException(String message) {
        super(message);
    }
}
