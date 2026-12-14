# Approval Workflow API — JWT + MongoDB

Spring Boot · Java 21+ · Spring Security (Stateless JWT) · MongoDB · springdoc OpenAPI.

## Overview

This project implements a role-based Approval Workflow API backed by MongoDB (`users` and `requests` collections) and secured using stateless JWT authentication (`Authorization: Bearer <token>`).

- **Authentication**: `/api/auth/register`, `/api/auth/login`, `/api/auth/me`
- **Roles**:
  - `USER`: Register, create/edit/submit/delete own `DRAFT` requests, view own requests
  - `REVIEWER`: View all requests, approve/reject/escalate `PENDING` or `ESCALATED` requests
  - `ADMIN`: Manage users (create, activate/deactivate, update role), assign reviewers, approve/reject/escalate, close, archive, and soft-delete requests
- **MongoDB**:
  - `users` collection with unique index on `email`
  - `requests` collection with unique index on `requestNo` and embedded `createdBy`, `assignedReviewer`, `sla`, `decision`, and `history`

## Run Locally

### 1. Start MongoDB (Docker or local MongoDB on `localhost:27017`)

```bash
docker compose up -d
```

Or configure a remote MongoDB Atlas URI via environment variable:

```bash
export MONGODB_URI="mongodb+srv://<user>:<password>@<cluster>/approval_flow_db"
export JWT_SECRET="your-256-bit-secret-key-at-least-32-characters-long"
```

### 2. Optional: Import sample data

```bash
mongoimport --uri="mongodb://localhost:27017/approval_flow_db" --collection=users --jsonArray --file=sample-data/users.json
mongoimport --uri="mongodb://localhost:27017/approval_flow_db" --collection=requests --jsonArray --file=sample-data/requests.json
```

All seeded sample users use the password `Password@123`.

### 3. Run the application

```bash
./mvnw spring-boot:run
```

- API Base URL: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui/index.html` (use **Authorize** with the JWT from `/api/auth/login`)
- OpenAPI Spec: `http://localhost:8080/v3/api-docs`

## Endpoints

### Auth
| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register as `USER` and get JWT |
| POST | `/api/auth/login` | Public | Login with email/password and get JWT |
| GET | `/api/auth/me` | Authenticated | Get current user profile |

### Users
| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/api/users` | `ADMIN`, `REVIEWER` | List all users |
| GET | `/api/users/{id}` | `ADMIN`, `REVIEWER`, or self | Get user by id |
| POST | `/api/users` | `ADMIN` | Create user with specified role |
| PATCH | `/api/users/{id}/active` | `ADMIN` | Activate / deactivate user |
| PATCH | `/api/users/{id}/role` | `ADMIN` | Update user role |

### Requests
| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/api/requests` | Any active user | Create `DRAFT` request |
| PUT | `/api/requests/{id}` | Creator | Update `DRAFT` request |
| GET | `/api/requests` | Any (`USER` sees own only) | Filter & paginate requests |
| GET | `/api/requests/{id}` | Creator, `REVIEWER`, `ADMIN` | Get single request |
| GET | `/api/requests/by-user/{userId}` | Self, `REVIEWER`, `ADMIN` | List requests by user |
| POST | `/api/requests/{id}/submit` | Creator | `DRAFT` → `PENDING` |
| PATCH | `/api/requests/{id}/assign/{reviewerId}` | `ADMIN` | Assign reviewer |
| POST | `/api/requests/{id}/approve` | `REVIEWER` / `ADMIN` | `PENDING`/`ESCALATED` → `APPROVED` |
| POST | `/api/requests/{id}/reject` | `REVIEWER` / `ADMIN` | `PENDING`/`ESCALATED` → `REJECTED` |
| POST | `/api/requests/{id}/escalate` | `REVIEWER` / `ADMIN` | `PENDING` → `ESCALATED` |
| POST | `/api/requests/{id}/close` | `ADMIN` | `APPROVED`/`REJECTED` → `CLOSED` |
| POST | `/api/requests/{id}/archive` | `ADMIN` | Archive `CLOSED` request |
| DELETE | `/api/requests/{id}` | Creator or `ADMIN` | Soft-delete `DRAFT` request |
