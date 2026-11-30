package cn.njuit.data.domain.ingest;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 覆盖导入的合并器：只返回相对旧记录发生变化的字段，供版本快照使用（INV-06）。
 *
 * <p>实现来源：T013。
 */
public final class RecordMerger {

    /**
     * @return 发生变化的键值对；无变化时返回空 Map
     */
    public <K, V> Map<K, V> merge(Map<K, V> existing, Map<K, V> incoming) {
        Map<K, V> changed = new LinkedHashMap<>();
        if (incoming == null) {
            return changed;
        }
        Map<K, V> base = existing == null ? new LinkedHashMap<>() : existing;
        for (Map.Entry<K, V> entry : incoming.entrySet()) {
            V oldValue = base.get(entry.getKey());
            V newValue = entry.getValue();
            boolean same = oldValue == null ? newValue == null : oldValue.equals(newValue);
            if (!same) {
                changed.put(entry.getKey(), newValue);
            }
        }
        return changed;
    }
}
