package cn.njuit.data.application.ingest;

import java.time.LocalDate;

/**
 * 提交入库的一行原始数据（模板/采集器/接口共用）。
 *
 * <p>实现来源：T022。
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

    public ImportRow(int rowNo, String enterpriseName, String jobName, String province, String city,
                     LocalDate publishDate, String description, Integer salaryMin, Integer salaryMax) {
        this.rowNo = rowNo;
        this.enterpriseName = enterpriseName;
        this.jobName = jobName;
        this.province = province;
        this.city = city;
        this.publishDate = publishDate;
        this.description = description;
        this.salaryMin = salaryMin;
        this.salaryMax = salaryMax;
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
}
