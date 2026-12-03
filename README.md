# Reserve Desk

An Angular order console backed by two independently running Java 17 services. Orders owns the order lifecycle and its SQLite database. Inventory owns stock balances and a durable reservation decision for each order ID. Nginx serves Angular and routes its API calls.

## Run
Run `docker compose up --build` in the repository root. Open http://localhost:8083. Receive 10 units of a SKU, then submit two orders of 7 units each. One succeeds, the other is declined, and 3 units remain. Run `python3 tests/scenario.py` against the running stack for a repeatable test using a unique SKU.

## Failure recovery
Orders persists a PENDING row before contacting Inventory. A background worker sends the reservation and retries network failures with bounded exponential backoff. Inventory debits stock and records the outcome in one database transaction. A repeated order ID returns its original decision, including declines. A crash after the stock debit and before Orders saves the reply is recovered by replaying that ID. Reusing an ID with a different payload returns a conflict.

To exercise an outage, first receive inventory. Stop inventory with `docker compose stop inventory`, submit an order using an already-loaded SKU, then run `docker compose start inventory`. Orders continues accepting requests and processes the backlog once inventory returns. The UI polls both services independently.

## API
- GET /api/stock lists current balances. POST /api/stock accepts sku and qty as form fields.
- POST /api/orders accepts id (UUID), sku and qty. GET /api/orders lists the latest 200 orders.
- Inventory's internal POST /reserve accepts the same order fields. A write transaction serializes competing stock updates.
- Stocks and orders start empty. Named volumes persist across restarts.

This local demonstration has one order worker and one inventory writer database. Stock receipts are additive and require manual reconciliation if their response is lost. Authentication and a replicated datastore would be needed for a shared production deployment.

