package cn.njuit.data.domain.ingest;

import java.time.LocalDate;

/**
 * 招聘信息的去重指纹：企业 + 岗位 + 城市 + 发布日。
 *
 * <p>实现来源：T012。
 */
public final class PostingFingerprint {

    private final String enterprise;
    private final String job;
    private final String city;
    private final LocalDate date;

    public PostingFingerprint(String enterprise, String job, String city, LocalDate date) {
        this.enterprise = enterprise;
        this.job = job;
        this.city = city;
        this.date = date;
    }

    public String enterprise() {
        return enterprise;
    }

    public String job() {
        return job;
    }

    public String city() {
        return city;
    }

    public LocalDate date() {
        return date;
    }
}
