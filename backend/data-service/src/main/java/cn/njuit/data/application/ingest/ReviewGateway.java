package cn.njuit.data.application.ingest;

/** 把覆盖导入登记为系统服务的复核单；不可用时返回 false，由调用方提示。 */
public interface ReviewGateway {

    boolean requestReview(long batchId, long requestedBy, int rowCount);
}
