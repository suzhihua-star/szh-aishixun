package cn.njuit.data.application.proposal;


/**
 * 建议持久化行（AC-18）。
 *
 * <p>实现来源：T040。
 */
public class ProposalRow {

    private Long id;
    private String proposalNo;
    private String academicYear;
    private String proposalType;
    private String title;
    private String content;
    private String rationale;
    private String evidenceStatus;
    private String reviewStatus;
    private Long proposerId;
    private Integer versionNo;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getProposalNo() {
        return proposalNo;
    }

    public void setProposalNo(String proposalNo) {
        this.proposalNo = proposalNo;
    }

    public String getAcademicYear() {
        return academicYear;
    }

    public void setAcademicYear(String academicYear) {
        this.academicYear = academicYear;
    }

    public String getProposalType() {
        return proposalType;
    }

    public void setProposalType(String proposalType) {
        this.proposalType = proposalType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getRationale() {
        return rationale;
    }

    public void setRationale(String rationale) {
        this.rationale = rationale;
    }

    public String getEvidenceStatus() {
        return evidenceStatus;
    }

    public void setEvidenceStatus(String evidenceStatus) {
        this.evidenceStatus = evidenceStatus;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(String reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public Long getProposerId() {
        return proposerId;
    }

    public void setProposerId(Long proposerId) {
        this.proposerId = proposerId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    /** 依据行。 */
    public static class EvidenceRow {

        private Long proposalId;
        private String evidenceType;
        private Long statSnapshotId;
        private Long forecastResultId;
        private Long recordVersionId;
        private String note;

        public Long getProposalId() {
            return proposalId;
        }

        public void setProposalId(Long proposalId) {
            this.proposalId = proposalId;
        }

        public String getEvidenceType() {
            return evidenceType;
        }

        public void setEvidenceType(String evidenceType) {
            this.evidenceType = evidenceType;
        }

        public Long getStatSnapshotId() {
            return statSnapshotId;
        }

        public void setStatSnapshotId(Long statSnapshotId) {
            this.statSnapshotId = statSnapshotId;
        }

        public Long getForecastResultId() {
            return forecastResultId;
        }

        public void setForecastResultId(Long forecastResultId) {
            this.forecastResultId = forecastResultId;
        }

        public Long getRecordVersionId() {
            return recordVersionId;
        }

        public void setRecordVersionId(Long recordVersionId) {
            this.recordVersionId = recordVersionId;
        }

        public String getNote() {
            return note;
        }

        public void setNote(String note) {
            this.note = note;
        }
    }

    /** 项目行。 */
    public static class ProjectRow {

        private Long proposalId;
        private String itemName;
        private String description;
        private String deliverable;
        private Integer sortNo;

        public Long getProposalId() {
            return proposalId;
        }

        public void setProposalId(Long proposalId) {
            this.proposalId = proposalId;
        }

        public String getItemName() {
            return itemName;
        }

        public void setItemName(String itemName) {
            this.itemName = itemName;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getDeliverable() {
            return deliverable;
        }

        public void setDeliverable(String deliverable) {
            this.deliverable = deliverable;
        }

        public Integer getSortNo() {
            return sortNo;
        }

        public void setSortNo(Integer sortNo) {
            this.sortNo = sortNo;
        }
    }

    /** 评审行。 */
    public static class ReviewRow {

        private Long proposalId;
        private Long reviewerId;
        private String decision;
        private String comment;
        private Integer roundNo;

        public Long getProposalId() {
            return proposalId;
        }

        public void setProposalId(Long proposalId) {
            this.proposalId = proposalId;
        }

        public Long getReviewerId() {
            return reviewerId;
        }

        public void setReviewerId(Long reviewerId) {
            this.reviewerId = reviewerId;
        }

        public String getDecision() {
            return decision;
        }

        public void setDecision(String decision) {
            this.decision = decision;
        }

        public String getComment() {
            return comment;
        }

        public void setComment(String comment) {
            this.comment = comment;
        }

        public Integer getRoundNo() {
            return roundNo;
        }

        public void setRoundNo(Integer roundNo) {
            this.roundNo = roundNo;
        }

    }
}
