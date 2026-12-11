package cn.njuit.data.application.proposal;

/**
 * 配套项目维护命令（AC-18）。
 *
 * <p>只允许修改项目名称、说明、交付物、负责人、截止日期与执行状态；
 * 项目仍归属原建议，不能借此跨建议移动。
 */
public class ProjectUpdateCommand {

    private String itemName;
    private String description;
    private String deliverable;
    private Long ownerId;
    private String dueDate;
    private String status;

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

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }

    public String getDueDate() {
        return dueDate;
    }

    public void setDueDate(String dueDate) {
        this.dueDate = dueDate;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
