package com.jqlh.lee.app.domain.executor

import com.jqlh.lee.app.domain.model.ExchangeSymbol

/**
 * 交易所币种仓库 (Phase 7.3-C)。
 * 职责：提供全量币种列表及搜索能力。
 */
interface ExchangeSymbolRepository {
    fun getAllSymbols(): List<ExchangeSymbol>
}

class DefaultExchangeSymbolRepository : ExchangeSymbolRepository {
    private val directory = listOf(
        ExchangeSymbol("BTC/USDT", true, true),
        ExchangeSymbol("ETH/USDT", true, true),
        ExchangeSymbol("DOGE/USDT", true, true),
        ExchangeSymbol("SOL/USDT", true, true),
        ExchangeSymbol("BNB/USDT", true, true),
        ExchangeSymbol("XRP/USDT", true, true),
        ExchangeSymbol("ADA/USDT", true, true),
        ExchangeSymbol("DOT/USDT", true, true),
        ExchangeSymbol("MATIC/USDT", true, true),
        ExchangeSymbol("LTC/USDT", true, true),
        ExchangeSymbol("SHIB/USDT", true, true),
        ExchangeSymbol("AVAX/USDT", true, true),
        ExchangeSymbol("LINK/USDT", true, true),
        ExchangeSymbol("UNI/USDT", true, true),
        ExchangeSymbol("FET/USDT", true, true),
        ExchangeSymbol("ICP/USDT", true, true),
        ExchangeSymbol("NEAR/USDT", true, true),
        ExchangeSymbol("APT/USDT", true, true),
        ExchangeSymbol("OP/USDT", true, true),
        ExchangeSymbol("ARB/USDT", true, true),
        ExchangeSymbol("STX/USDT", true, true),
        ExchangeSymbol("OKB/USDT", true, false),
        ExchangeSymbol("PEPE/USDT", true, true),
        ExchangeSymbol("ORDI/USDT", true, true),
        ExchangeSymbol("SATS/USDT", true, true),
        ExchangeSymbol("TIA/USDT", true, true),
        ExchangeSymbol("INJ/USDT", true, true),
        ExchangeSymbol("KAS/USDT", true, false),
        ExchangeSymbol("FIL/USDT", true, true),
        ExchangeSymbol("ATOM/USDT", true, true),
        ExchangeSymbol("ETC/USDT", true, true),
        ExchangeSymbol("BCH/USDT", true, true)
    )

    override fun getAllSymbols(): List<ExchangeSymbol> = directory
}
