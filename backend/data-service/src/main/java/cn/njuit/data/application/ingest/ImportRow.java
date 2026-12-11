package cn.njuit.data.application.ingest;

import java.time.LocalDate;

/**
 * 提交入库的一行原始数据（模板 / 采集器 / 数据集导入共用）。
 *
 * <p>实现来源：T022、T076。</p>
 */
public final class ImportRow {

    private final int rowNo;
    private final String enterpriseName;
    private final String jobName;
    private final String province;
    private final String city;
    private final LocalDate publishDate;
    private final String description;
    private final Integer salaryMin;
    private final Integer salaryMax;
    private final String education;
    private final String educationRaw;
    private final String experienceRaw;
    private final Integer experienceMin;
    private final Integer experienceMax;
    private final String postingType;
    private final String jobCategory;
    private final String externalId;

    /** 模板/接口导入用的最小构造：数据集专属字段留空。 */
    public ImportRow(int rowNo, String enterpriseName, String jobName, String province, String city,
                     LocalDate publishDate, String description, Integer salaryMin, Integer salaryMax) {
        this(rowNo, enterpriseName, jobName, province, city, publishDate, description, salaryMin,
                salaryMax, null, null, null, null, null, null, null, null);
    }

    public ImportRow(int rowNo, String enterpriseName, String jobName, String province, String city,
                     LocalDate publishDate, String description, Integer salaryMin, Integer salaryMax,
                     String education, String educationRaw, String experienceRaw,
                     Integer experienceMin, Integer experienceMax, String postingType,
                     String jobCategory, String externalId) {
        this.rowNo = rowNo;
        this.enterpriseName = enterpriseName;
        this.jobName = jobName;
        this.province = province;
        this.city = city;
        this.publishDate = publishDate;
        this.description = description;
        this.salaryMin = salaryMin;
        this.salaryMax = salaryMax;
        this.education = education;
        this.educationRaw = educationRaw;
        this.experienceRaw = experienceRaw;
        this.experienceMin = experienceMin;
        this.experienceMax = experienceMax;
        this.postingType = postingType;
        this.jobCategory = jobCategory;
        this.externalId = externalId;
    }

    /** 仅补省份的副本：CSV 只提供城市时由区域字典解析后使用。 */
    public ImportRow withProvince(String newProvince) {
        return new ImportRow(rowNo, enterpriseName, jobName, newProvince, city, publishDate,
                description, salaryMin, salaryMax, education, educationRaw, experienceRaw,
                experienceMin, experienceMax, postingType, jobCategory, externalId);
    }

    public int rowNo() {
        return rowNo;
    }

    public String enterpriseName() {
        return enterpriseName;
    }

    public String jobName() {
        return jobName;
    }

    public String province() {
        return province;
    }

    public String city() {
        return city;
    }

    public LocalDate publishDate() {
        return publishDate;
    }

    public String description() {
        return description;
    }

    public Integer salaryMin() {
        return salaryMin;
    }

    public Integer salaryMax() {
        return salaryMax;
    }

    public String education() {
        return education;
    }

    public String educationRaw() {
        return educationRaw;
    }

    public String experienceRaw() {
        return experienceRaw;
    }

    public Integer experienceMin() {
        return experienceMin;
    }

    public Integer experienceMax() {
        return experienceMax;
    }

    public String postingType() {
        return postingType;
    }

    public String jobCategory() {
        return jobCategory;
    }

    public String externalId() {
        return externalId;
    }
}
