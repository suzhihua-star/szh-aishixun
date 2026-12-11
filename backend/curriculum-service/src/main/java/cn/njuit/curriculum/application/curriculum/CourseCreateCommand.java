package cn.njuit.curriculum.application.curriculum;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 增设课程的输入。课程号/名称必填，学分、学时、简介与初始知识点可选。
 */
public class CourseCreateCommand {

    private String courseCode;
    private String courseName;
    private BigDecimal credit;
    private Integer hours;
    private String description;
    private List<Long> kpIds = new ArrayList<Long>();

    public String getCourseCode() {
        return courseCode;
    }

    public void setCourseCode(String courseCode) {
        this.courseCode = courseCode;
    }

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    public BigDecimal getCredit() {
        return credit;
    }

    public void setCredit(BigDecimal credit) {
        this.credit = credit;
    }

    public Integer getHours() {
        return hours;
    }

    public void setHours(Integer hours) {
        this.hours = hours;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public List<Long> getKpIds() {
        return kpIds;
    }

    public void setKpIds(List<Long> kpIds) {
        this.kpIds = kpIds == null ? new ArrayList<Long>() : kpIds;
    }
}
