package cn.njuit.data.application.ingest;

/** 一行待复核的覆盖写入：目标招聘需求 + 新值。 */
public final class OverwriteCandidate {

    private final long postingId;
    private final ImportRow row;

    public OverwriteCandidate(long postingId, ImportRow row) {
        this.postingId = postingId;
        this.row = row;
    }

    public long postingId() {
        return postingId;
    }

    public ImportRow row() {
        return row;
    }
}
