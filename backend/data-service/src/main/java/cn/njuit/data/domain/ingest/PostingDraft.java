package cn.njuit.data.domain.ingest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 待入库的招聘信息草稿。
 *
 * <p>实现来源：T012。
 */
public final class PostingDraft {

    private final String job;
    private final String city;
    private final LocalDate date;
    private final String description;
    private final List<String> skills;

    private PostingDraft(String job, String city, LocalDate date, String description, List<String> skills) {
        this.job = job;
        this.city = city;
        this.date = date;
        this.description = description;
        this.skills = skills == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(skills));
    }

    public static PostingDraft of(String job, String city, LocalDate date, String description, List<String> skills) {
        return new PostingDraft(job, city, date, description, skills);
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

    public String description() {
        return description;
    }

    public List<String> skills() {
        return skills;
    }
}
