# 审计失败阻断（fail-closed）运维说明

> 对应：AC-20、T060。原则：**没有审计，就没有成功**。

## 1. 触发条件

任一情况使 `audit_log` 无法写入：

- 表被误改（`RENAME`、`DROP`、触发器被删）；
- 磁盘/表空间满、`innodb` 只读或实例不可用；
- 权限被收回、触发器 `SIGNAL` 导致写入失败；
- 连接池耗尽导致 INSERT 超时。

## 2. 系统行为

| 环节 | 行为 |
|---|---|
| 审计写入 | `AuditService.record` 捕获 `DataAccessException`，抛 `AuditUnavailableException`（`4001`） |
| 主操作 | 同一事务回滚，不落业务数据；复核、权限变更、导出均同此 |
| 接口响应 | HTTP `503`，统一响应体 `{"code":4001,"message":"审计服务不可用","traceId":"..."}` |
| 日志 | 一行 WARN：`审计写入失败，主操作将回滚（traceId=..., event=..., object=类型:id）` |
| 页面表现 | 错误态显示「审计服务不可用」及 traceId 参考编号，可据此检索日志 |

## 3. 处置步骤

1. 用页面参考编号在日志中检索 `traceId`，确认失败事件与对象；
2. 检查 `audit_log` 是否存在、触发器是否在位：
   `SHOW TABLES LIKE 'audit_log%'; SHOW TRIGGERS LIKE 'audit_log';`
3. 恢复表或触发器后，先手工验证一次写入（登录一次即可），确认恢复；
4. 让用户重试原操作；系统不会自动补写失败期间的业务动作，**不要事后编造审计**；
5. 若为存储空间问题，先扩容再恢复写入，切勿临时关闭审计开关。

## 4. 禁止事项

- 不提供「关闭审计继续操作」的开关（违者视为违反 INV-02）；
- 不通过删除/改写审计表来绕过故障；
- 不在故障期间手工插入业务数据后再补审计（顺序与主体无法保证）。

## 5. 验证证据

- 自动化：`backend/system-service/src/test/java/cn/njuit/system/audit/AuditFailClosedTest.java`
  - `failedAuditRollsBackBusinessWriteAndLogsTraceId`：改名 `audit_log` 后授权操作抛 `AUDIT_UNAVAILABLE`、`sys_user_role` 0 新增、告警日志含 traceId；
  - `normalAuditLetsBusinessWriteThrough`：恢复后授权成功且留审计。
- 演练记录：`mvn -pl system-service -am -Dtest=AuditFailClosedTest test`（2/2 通过）。
