package cn.njuit.curriculum.application.curriculum;

import java.util.List;

/**
 * 已有课程补充知识点请求。
 */
public class CourseKpAddCommand {

    private List<Long> kpIds;

    public List<Long> getKpIds() {
        return kpIds;
    }

    public void setKpIds(List<Long> kpIds) {
        this.kpIds = kpIds;
    }
}
