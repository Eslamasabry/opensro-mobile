package com.opensro.mobile.session

import com.opensro.core.bot.CommandDispatcher
import com.opensro.core.protocol.OpenSroTransport
import com.opensro.core.protocol.WireFrame
import com.opensro.core.protocol.WorldCommandEncoder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt

class TransportCommandDispatcher(
    private val transport: OpenSroTransport,
) : CommandDispatcher {
    private val moveRequestIds = AtomicInteger(1)

    override fun sendMove(regionId: Int, x: Float, y: Float, z: Float, cosGid: Long?): Boolean {
        val reqId = moveRequestIds.getAndIncrement()
        return emit(
            WorldCommandEncoder.encodePredictedMove(
                requestId = reqId,
                regionId = regionId,
                x = x.roundToInt().coerceIn(-32768, 32767),
                y = y.roundToInt().coerceIn(-32768, 32767),
                z = z.roundToInt().coerceIn(-32768, 32767),
                cosGid = cosGid,
            ),
        )
    }

    override fun sendSelect(gid: Long): Boolean =
        emit(WorldCommandEncoder.encodeSelectTarget(gid))

    override fun sendRelease(gid: Long): Boolean =
        emit(WorldCommandEncoder.encodeReleaseTarget(gid))

    override fun sendAttack(gid: Long): Boolean =
        emit(WorldCommandEncoder.encodeNormalAttack(gid))

    override fun sendSkill(skillId: Int, targetGid: Long?): Boolean =
        emit(WorldCommandEncoder.encodeCastSkill(skillId, targetGid))

    override fun sendPickup(itemGid: Long): Boolean =
        emit(WorldCommandEncoder.encodePickup(itemGid))

    override fun sendCosPickup(cosGid: Long, itemGid: Long): Boolean =
        emit(WorldCommandEncoder.encodeCosPickup(cosGid, itemGid))

    override fun sendItemUse(slot: Int, typeFlags: Int): Boolean =
        emit(WorldCommandEncoder.encodeItemUse(slot, typeFlags))

    override fun sendBerserk(): Boolean =
        emit(WorldCommandEncoder.encodeBerserk())

    override fun sendRebirth(choice: Int): Boolean =
        emit(WorldCommandEncoder.encodeRebirth(choice))

    override fun sendNpcOpenShop(npcGid: Long): Boolean =
        emit(WorldCommandEncoder.encodeNpcOpenShop(npcGid))

    override fun sendShopBuy(npcGid: Long, tab: Int, shopSlot: Int, quantity: Int): Boolean =
        emit(WorldCommandEncoder.encodeShopBuy(npcGid, tab, shopSlot, quantity))

    override fun sendShopSell(npcGid: Long, bagSlot: Int, quantity: Int): Boolean =
        emit(WorldCommandEncoder.encodeShopSell(npcGid, bagSlot, quantity))

    override fun sendRepairAll(npcGid: Long): Boolean =
        emit(WorldCommandEncoder.encodeRepairAll(npcGid))

    override fun sendStorageList(npcGid: Long): Boolean =
        emit(WorldCommandEncoder.encodeStorageListRequest(npcGid))

    override fun sendStorageOpen(npcGid: Long): Boolean =
        emit(WorldCommandEncoder.encodeStorageOpen(npcGid))

    override fun sendStorageDeposit(npcGid: Long, bagSlot: Int, storageSlot: Int): Boolean =
        emit(WorldCommandEncoder.encodeStorageDeposit(npcGid, bagSlot, storageSlot))

    override fun sendPortalUse(gateGid: Long, targetNodeId: Long): Boolean =
        emit(WorldCommandEncoder.encodePortalUse(gateGid, targetNodeId))

    override fun sendChat(channel: Int, text: String, target: String): Boolean =
        emit(WorldCommandEncoder.encodeChat(channel, text, target))

    private fun emit(frame: WireFrame): Boolean =
        transport.sendFrame(frame.opcode, frame.payload)
}