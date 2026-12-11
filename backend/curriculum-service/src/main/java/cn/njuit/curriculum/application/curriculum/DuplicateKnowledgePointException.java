package cn.njuit.curriculum.application.curriculum;

/**
 * 知识点编码重复（AC-29）：由接口层映射为 409，避免覆盖既有目录项。
 */
public class DuplicateKnowledgePointException extends RuntimeException {

    public DuplicateKnowledgePointException(String message) {
        super(message);
    }
}
