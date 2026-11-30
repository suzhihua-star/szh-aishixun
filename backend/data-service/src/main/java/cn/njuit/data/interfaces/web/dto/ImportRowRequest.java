package cn.njuit.data.interfaces.web.dto;

import cn.njuit.data.application.ingest.ImportRow;

import java.time.LocalDate;

/**
 * 导入提交中的单行数据（HTTP 层）。
 *
 * <p>实现来源：T023。
 */
public final class ImportRowRequest {

    private int rowNo;
    private String enterpriseName;
    private String jobName;
    private String province;
    private String city;
    private LocalDate publishDate;
    private String description;
    private Integer salaryMin;
    private Integer salaryMax;

    public ImportRow toDomain() {
        return new ImportRow(rowNo, enterpriseName, jobName, province, city, publishDate, description,
                salaryMin, salaryMax);
    }

    public int getRowNo() {
        return rowNo;
    }

    public void setRowNo(int rowNo) {
        this.rowNo = rowNo;
    }

    public String getEnterpriseName() {
        return enterpriseName;
    }

    public void setEnterpriseName(String enterpriseName) {
        this.enterpriseName = enterpriseName;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public LocalDate getPublishDate() {
        return publishDate;
    }

    public void setPublishDate(LocalDate publishDate) {
        this.publishDate = publishDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getSalaryMin() {
        return salaryMin;
    }

    public void setSalaryMin(Integer salaryMin) {
        this.salaryMin = salaryMin;
    }

    public Integer getSalaryMax() {
        return salaryMax;
    }

    public void setSalaryMax(Integer salaryMax) {
        this.salaryMax = salaryMax;
    }
}
