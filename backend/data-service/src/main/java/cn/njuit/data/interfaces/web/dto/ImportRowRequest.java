package cn.njuit.data.interfaces.web.dto;

import cn.njuit.data.application.dataset.DatasetTaxonomy;
import cn.njuit.data.application.ingest.ImportRow;

import java.time.LocalDate;

/**
 * 导入提交中的单行数据（HTTP 层）。
 *
 * <p>实现来源：T023。CSV 与智联 19 列表格对齐后，学历/经验/招聘类别等字段
 * 在此按 {@link DatasetTaxonomy} 归一，再走与数据集导入相同的入库链路。</p>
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
    /** 原始学历文本（本科/大专…），归一为 job_posting.education。 */
    private String educationRaw;
    /** 原始经验文本（1-3年…），归一为 experience_min/max。 */
    private String experienceRaw;
    /** 原始招聘类别（全职/实习…），归一为 posting_type。 */
    private String postingType;
    /** 初级分类，写入 job_category。 */
    private String jobCategory;

    public ImportRow toDomain() {
        Integer[] experience = DatasetTaxonomy.experience(experienceRaw);
        return new ImportRow(rowNo, enterpriseName, jobName, province, city, publishDate,
                DatasetTaxonomy.cleanText(description), salaryMin, salaryMax,
                DatasetTaxonomy.education(educationRaw), emptyToNull(educationRaw),
                emptyToNull(experienceRaw), experience[0], experience[1],
                DatasetTaxonomy.postingType(postingType), emptyToNull(jobCategory), null);
    }

    private static String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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

    public String getEducationRaw() {
        return educationRaw;
    }

    public void setEducationRaw(String educationRaw) {
        this.educationRaw = educationRaw;
    }

    public String getExperienceRaw() {
        return experienceRaw;
    }

    public void setExperienceRaw(String experienceRaw) {
        this.experienceRaw = experienceRaw;
    }

    public String getPostingType() {
        return postingType;
    }

    public void setPostingType(String postingType) {
        this.postingType = postingType;
    }

    public String getJobCategory() {
        return jobCategory;
    }

    public void setJobCategory(String jobCategory) {
        this.jobCategory = jobCategory;
    }
}
