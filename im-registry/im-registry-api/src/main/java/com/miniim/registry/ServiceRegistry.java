package com.miniim.registry;

import java.util.List;
import java.util.Optional;

/**
 * 服务注册发现抽象。
 * 实现类：{@code RedisServiceRegistry}、{@code NacosServiceRegistry}
 */
public interface ServiceRegistry {

    /** 注册当前节点 */
    void register(NodeInfo node);

    /** 注销节点 */
    void deregister(String nodeId);

    /** 查询用户所在网关节点 */
    Optional<NodeInfo> lookup(Long userId);

    /** 获取所有在线节点 */
    List<NodeInfo> getAllNodes();

    /** 心跳续期 */
    void heartbeat(String nodeId);

    /** 更新节点上的用户列表 */
    void updateUserBinding(String nodeId, Long userId, boolean online);
}
