# OKX Integration Plan

This document outlines the purpose of the current `OkxTradeExecutor` and the steps required to integrate it with the real OKX API in the future.

## Current `OkxTradeExecutor` Responsibilities

The `OkxTradeExecutor` in its current form is a **non-functional skeleton** designed to act as a placeholder in the application's architecture. Its sole responsibilities are:

1.  **Implement the `TradeExecutor` Interface**: It satisfies the contract required by the `StrategyRunner` and `BacktestEngine`.
2.  **Map Signals to Requests**: It translates the abstract `StrategySignal` (`LONG`, `SHORT`) from the domain layer into a specific `OkxOrderRequest` data structure.
3.  **Log Intent**: It does **not** perform any network requests. Instead, it logs the mapped `OkxOrderRequest` to Logcat, providing a verifiable trace of what *would* be sent to the exchange.

This approach allows the core domain logic to remain completely decoupled from any specific exchange, while providing a clear "plug-in point" for real-world execution.

## Future Integration Steps (High-Level)

To connect this executor to the real OKX API, the following steps would be necessary:

1.  **Create a Secure API Key Storage Mechanism**:
    *   API keys must **never** be stored in plaintext in the codebase or version control.
    *   A secure solution, such as Android's `EncryptedSharedPreferences` or a dedicated secure vault, should be implemented to store the user's API Key, Secret, and Passphrase. This would likely live in a new `data` or `auth` layer.

2.  **Develop a Dedicated OKX API Client**:
    *   A new class, perhaps named `OkxApiClient`, would be created outside of the `domain` layer (likely in the `data` layer).
    *   This class would be responsible for all networking tasks using a library like Retrofit or Ktor.
    *   It would handle the specifics of OKX API authentication, including signing requests with the user's credentials.
    *   It would contain methods like `placeOrder(orderRequest: OkxOrderRequest)` that execute the actual HTTP requests.

3.  **Update `OkxTradeExecutor`**:
    *   The `OkxTradeExecutor` would be modified to accept the `OkxApiClient` as a dependency in its constructor.
    *   Instead of just logging the `OkxOrderRequest`, the `execute` method would call `apiClient.placeOrder(orderRequest)`.
    *   Error handling (e.g., for network failures or API errors from OKX) would need to be added.

4.  **Dependency Injection**:
    *   A dependency injection framework (like Hilt or Koin) would be introduced to manage the creation and provision of the `OkxApiClient` and `OkxTradeExecutor` instances throughout the app. This ensures that the components are loosely coupled and easy to test.

By following this plan, the core, deterministic `domain` logic remains untouched, and the complexities of networking and security are correctly isolated in the appropriate layers of the application.
