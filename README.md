# Shop E-Commerce API

A Spring Boot REST API for managing products and orders, with JWT auth,
role-based access, a stacking discount engine, and optimistic locking so two
orders can't oversell the last unit of stock.

## Setup

Requires Java 17+ and Maven 3.6+.

```bash
./mvnw spring-boot:run
```

Starts at `http://localhost:8080`. Run tests with `./mvnw test`.

Test users (seeded locally): `admin`/`admin123` (ADMIN), `premium`/`premium123`
(PREMIUM_USER), `user`/`user123` (USER).

## Design notes

- Layered architecture (controller → service → repository), DTOs separate
  from entities, JPA Specifications for dynamic product filtering.
- JWT auth, role-based authorization, BCrypt password hashing.
- Discounts use the strategy pattern: premium users get 10%, orders over
  $500 get another 5%, and they stack.
- Placing an order checks stock with an `@Version` column, so two
  concurrent orders for the last unit can't both succeed — one gets a 409
  and has to retry.
- H2 locally, PostgreSQL in other profiles, Flyway-managed migrations.
  Products use soft deletes (status-based, not row deletion).

## API

Swagger UI at `/swagger-ui.html`, OpenAPI spec at `/v3/api-docs`.

**Auth**

```http
POST /api/auth/login
{"username": "admin", "password": "admin123"}
```

Returns a JWT; send it as `Authorization: Bearer <token>` on everything else.

**Products**

| Method | Path | Notes |
|---|---|---|
| GET | `/api/products` | Filter by `name`, `minPrice`/`maxPrice`, `available`; paginated |
| GET | `/api/products/{id}` | |
| POST | `/api/products` | Admin only |
| PUT | `/api/products/{id}` | Admin only |
| DELETE | `/api/products/{id}` | Admin only, soft delete |

**Orders**

```http
POST /api/v1/orders
{"items": [{"productId": 1, "quantity": 2}]}
```

Returns the order with applied discounts and the final total. If stock
changed under you between the check and the write, this returns 409
instead of silently overselling.

## Validation and errors

All DTOs use Bean Validation (JSR-380); see
[VALIDATION_GUIDE.md](VALIDATION_GUIDE.md) for the full constraint list per
field. A validation failure looks like:

```json
{
  "status": 400,
  "error": "Validation Failed",
  "fieldErrors": { "price": "Price must be greater than 0" }
}
```

Standard status codes apply (400 for bad input/validation, 401/403 for
auth, 404, 409 for stock/duplicate conflicts, 500 otherwise).

## Database

`users`, `products` (status, name indexed), `orders` (user_id, status,
created_at indexed), `order_items` — see the Flyway migrations under
`src/main/resources/db/migration` for the exact columns.

## Project structure

```
src/main/java/com/assignment/shop/
├── config/     security/     products/
├── orders/     users/        discounts/
```

## Postman

Import `Shop_API.postman_collection.json`, set `base_url` to
`http://localhost:8080`, log in once to grab the token automatically.

## Build

```bash
./mvnw clean package
java -jar target/shop-0.0.1-SNAPSHOT.jar
```
