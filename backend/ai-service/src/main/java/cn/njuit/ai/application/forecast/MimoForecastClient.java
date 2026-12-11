package cn.njuit.ai.application.forecast;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * MiMo 预测分析客户端：把历史序列交给大模型，返回年度数值/区间/分析。
 *
 * <p>接口与 HTTP 实现分离，测试可注入假客户端，不依赖外网。
 */
public interface MimoForecastClient {

    /** 是否具备调用条件（当前实现要求 MIMO_API_KEY 非空）。 */
    boolean available();

    Result forecast(Request request);

    final class Request {

        private final String entityType;
        private final Long entityId;
        private final String regionCode;
        private final int horizonYears;
        private final List<Map<String, Object>> history;

        public Request(String entityType, Long entityId, String regionCode, int horizonYears,
                       List<Map<String, Object>> history) {
            this.entityType = entityType;
            this.entityId = entityId;
            this.regionCode = regionCode;
            this.horizonYears = horizonYears;
            this.history = history == null ? Collections.<Map<String, Object>>emptyList() : history;
        }

        public String getEntityType() {
            return entityType;
        }

        public Long getEntityId() {
            return entityId;
        }

        public String getRegionCode() {
            return regionCode;
        }

        public int getHorizonYears() {
            return horizonYears;
        }

        public List<Map<String, Object>> getHistory() {
            return history;
        }
    }

    final class Result {

        private final List<Point> points;
        private final String analysis;
        private final String methodNote;
        private final String modelVersion;

        public Result(List<Point> points, String analysis, String methodNote, String modelVersion) {
            this.points = points;
            this.analysis = analysis;
            this.methodNote = methodNote;
            this.modelVersion = modelVersion;
        }

        public List<Point> getPoints() {
            return points;
        }

        public String getAnalysis() {
            return analysis;
        }

        public String getMethodNote() {
            return methodNote;
        }

        public String getModelVersion() {
            return modelVersion;
        }
    }

    final class Point {

        private final int year;
        private final double value;
        private final double lower;
        private final double upper;

        public Point(int year, double value, double lower, double upper) {
            this.year = year;
            this.value = value;
            this.lower = lower;
            this.upper = upper;
        }

        public int getYear() {
            return year;
        }

        public double getValue() {
            return value;
        }

        public double getLower() {
            return lower;
        }

        public double getUpper() {
            return upper;
        }
    }
}
