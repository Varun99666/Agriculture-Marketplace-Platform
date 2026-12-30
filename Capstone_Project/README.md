# Fieldcart | Agriculture Marketplace Platform

Farmers set prices and sell by the kilogram to customers, retailers and wholesalers. The React UI supports direct orders, tracking, farm profiles, inventory and sales reporting. This is a classroom demo. Use fictitious contact and delivery details.

## Run locally

On Windows run **demo.cmd** from this folder. Open http://127.0.0.1:8080 after startup. Stop with Ctrl+C. The script uses the existing JAR if present. For a fresh checkout or after changes, use Node 22, JDK 21 and Maven 3.9 to rebuild in this order from Capstone_Project.

```powershell
cd Frontend
npm ci
npm run build
cd ../Backend
mvn clean package
java -jar target/fieldcart-1.jar --server.address=127.0.0.1
```

The default Spring profile runs all controllers together, stores H2 data in Backend/fieldcart.mv.db and delivers notifications through a local database poller. JWT signing keys rotate on restart unless JWT_SECRET is set. Sign out and log in again after restarting. For React development run npm run dev in Frontend with the backend running.

## Distributed deployment

Stop the local demo first. With Docker Compose installed, run these commands in Capstone_Project in PowerShell. Keep the same database password across restarts of the persistent volume. Save it privately in an ignored .env file if needed.

```powershell
$env:DB_PASSWORD = [guid]::NewGuid().ToString('N')
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
docker compose up --build
```

Open http://127.0.0.1:8080. Only the gateway is exposed. Use docker compose ps to check services and docker compose down to stop. This configuration is for local development with a private Docker network and plaintext internal connections.

React → Spring Cloud Gateway MVC → seven Spring Boot processes → shared MySQL schema. One image uses Spring profiles to select the controllers for each process. The gateway and services validate bearer JWTs. Passwords are hashed with BCrypt. The shared schema permits atomic checkout across products and purchases but couples releases and database permissions.

| Service | REST contract under /api | Purpose |
|---|---|---|
| Auth | POST auth/register, auth/login | Email, password and registration name/kind. Returns token valid for eight hours |
| Farmer | GET, PUT farmers | Own farm and location |
| Product | GET products, GET products/mine, POST products, PUT products/{id} | Search with q, category, location, max. Farmer edits title, category and price |
| Inventory | PUT inventory/{id} | Compare previous stock with current stock before replacing |
| Order | POST, GET orders and POST orders/{id}/{stage} | Reserve stock, history, fulfillment and cancellation |
| Payment | POST payments/{id} | Simulated payment, one receipt per order |
| Notification | GET notifications | Latest 50 order events for either participant |

Order and payment writes insert events in the same transaction. Publishers lock unsent rows, send event IDs keyed by order ID to Kafka topic order-events and mark them sent after acknowledgement. The notifications group reads the event details and inserts a notice using the event ID to prevent duplicates. To inspect messages after checkout run:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:9092 --topic order-events --from-beginning --max-messages 2
```

## Demonstration and viva

1. Register as FARMER. Save a farm name and location. Add Organic Rice, category Rice, ₹60/kg, 100 kg.
2. Open a separate private window, register as RETAILER and search for rice. Set 50 kg and add to cart. Enter a test delivery address and place the order.
3. The pending order reserves 50 kg. Click the simulated payment button for ₹3,000. No real money moves and no payment credentials are needed.
4. Refresh the farmer's Orders page. Mark packed, shipped and delivered. Refresh the buyer's Orders and Updates pages to see the current state and history.
5. Show the farmer Dashboard with ₹3,000 paid sales, 50 kg sold and 50 kg remaining. Repeat with a pending order and cancel it to demonstrate stock restoration.

**Why can't two buyers oversell?** A conditional SQL update checks available stock and quoted price in the same write. If any line fails, the entire cart transaction rolls back. Totals use the database price. The payment transition requires the authenticated buyer and PENDING stage.

**What is tested?** Run mvn test in Backend. MarketTest exercises the HTTP controllers through MockMvc with H2, including invalid JWT, overselling, payment replay, role checks, tracking and notification delivery. Docker, Kafka and browser behavior require separate smoke tests.

**Scope limits.** The cart lives in React memory and clears on reload. Each listing becomes an individual order. Pending reservations require payment or manual cancellation. Reports aggregate paid orders in the UI. Production deployment would need payment provider verification, expiration of abandoned reservations, durable Kafka operations, TLS and service-specific database permissions.

Use WTN_Phase2_<your roll number> as the remote repository name when submitting. Keep Lab_Practice_Exercises and Capstone_Project at the repository root.
