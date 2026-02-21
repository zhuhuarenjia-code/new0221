package com.jqlh.lee.app.util

import com.google.gson.*
import com.jqlh.lee.app.domain.model.EmaCrossParams
import com.jqlh.lee.app.domain.strategy.StrategyParams
import java.lang.reflect.Type

/**
 * GSON 工具类，处理多态序列化。
 */
import com.jqlh.lee.app.domain.executor.UserFacingReason

object GsonUtils {
    val gson: Gson = GsonBuilder()
        .registerTypeAdapter(StrategyParams::class.java, StrategyParamsAdapter())
        .registerTypeAdapterFactory(
            RuntimeTypeAdapterFactory.of(UserFacingReason::class.java, "type")
                .registerSubtype(UserFacingReason.Signal::class.java, "Signal")
                .registerSubtype(UserFacingReason.StopLoss::class.java, "StopLoss")
                .registerSubtype(UserFacingReason.TakeProfit::class.java, "TakeProfit")
                .registerSubtype(UserFacingReason.Manual::class.java, "Manual")
                .registerSubtype(UserFacingReason.Success::class.java, "Success")
                .registerSubtype(UserFacingReason.WaitingConfirmation::class.java, "WaitingConfirmation")
                .registerSubtype(UserFacingReason.DeniedHard::class.java, "DeniedHard")
                .registerSubtype(UserFacingReason.DeniedRisk::class.java, "DeniedRisk")
                .registerSubtype(UserFacingReason.ReplayNotAllowed::class.java, "ReplayNotAllowed")
                .registerSubtype(UserFacingReason.ReplayReady::class.java, "ReplayReady")
                .registerSubtype(UserFacingReason.EnvRestricted::class.java, "EnvRestricted")
                .registerSubtype(UserFacingReason.Unknown::class.java, "Unknown")
        )
        .create()

    private class StrategyParamsAdapter : JsonSerializer<StrategyParams>, JsonDeserializer<StrategyParams> {
        override fun serialize(src: StrategyParams, typeOfSrc: Type, context: JsonSerializationContext): JsonElement {
            val obj = JsonObject()
            obj.addProperty("type", src.javaClass.name)
            obj.add("data", context.serialize(src))
            return obj
        }

        override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): StrategyParams {
            val obj = json.asJsonObject
            val typeName = obj.get("type").asString
            val data = obj.get("data")

            // 简单映射，目前只有 EmaCrossParams
            return when (typeName) {
                EmaCrossParams::class.java.name -> context.deserialize(data, EmaCrossParams::class.java)
                else -> throw JsonParseException("Unknown StrategyParams type: $typeName")
            }
        }
    }
}
