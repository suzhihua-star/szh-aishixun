package cn.njuit.curriculum.persistence;

/**
 * 课程行（TABLE-21 course）。
 *
 * <p>实现来源：T036。
 */
public class CourseRow {

    private Long id;
    private String courseCode;
    private String courseName;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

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
}
