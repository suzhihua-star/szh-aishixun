package cn.njuit.data.interfaces.web;

/**
 * 技能改名、合并、别名的请求体。
 *
 * <p>实现来源：T027。
 */
public class SkillRequests {

    private SkillRequests() {
    }

    /** 修正技能名。 */
    public static class RenameRequest {
        private String newName;

        public String getNewName() {
            return newName;
        }

        public void setNewName(String newName) {
            this.newName = newName;
        }
    }

    /** 合并两个技能标签。 */
    public static class MergeRequest {
        private Long sourceId;
        private Long targetId;

        public Long getSourceId() {
            return sourceId;
        }

        public void setSourceId(Long sourceId) {
            this.sourceId = sourceId;
        }

        public Long getTargetId() {
            return targetId;
        }

        public void setTargetId(Long targetId) {
            this.targetId = targetId;
        }
    }

    /** 新增同义别名。 */
    public static class AliasRequest {
        private String aliasName;
        private String aliasType;

        public String getAliasName() {
            return aliasName;
        }

        public void setAliasName(String aliasName) {
            this.aliasName = aliasName;
        }

        public String getAliasType() {
            return aliasType;
        }

        public void setAliasType(String aliasType) {
            this.aliasType = aliasType;
        }
    }
}
