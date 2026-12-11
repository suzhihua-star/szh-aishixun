package cn.njuit.curriculum.application.curriculum;

/**
 * 课程号唯一约束冲突。单独建模，便于接口返回 409 而不是笼统的 400。
 */
public class DuplicateCourseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DuplicateCourseException(String message) {
        super(message);
    }
}
