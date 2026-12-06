# Request Lifecycle (State pattern)

A service request moves through the statuses below. Each status is a class in `com.campusfix.state`
that allows only its own actions; any other action is rejected with HTTP 409.

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : user submits request
    SUBMITTED --> ASSIGNED : admin assigns staff
    ASSIGNED --> IN_PROGRESS : staff starts work
    ASSIGNED --> SUBMITTED : staff rejects assignment
    IN_PROGRESS --> RESOLVED : staff records repair notes
    RESOLVED --> CLOSED : user confirms the fix
    RESOLVED --> SUBMITTED : user reports it is not fixed
    CLOSED --> [*]
```

| Status | Allowed actions |
|---|---|
| SUBMITTED | assign |
| ASSIGNED | start work, reject |
| IN_PROGRESS | resolve (repair notes required) |
| RESOLVED | close, reopen |
| CLOSED | none (terminal) |

Anything else, for example closing a SUBMITTED request, throws `InvalidStatusTransitionException`.

## Feedback after closing

Once a request is `CLOSED`, the person who reported it can rate the work with 1 to 5 stars and an optional comment.

| Rule | Where it is enforced |
|---|---|
| Only the requester can rate | `FeedbackService` (403 otherwise) |
| Only a `CLOSED` request can be rated | `FeedbackService` (409 otherwise) |
| One feedback per request | `UNIQUE (request_id)` in `V5__create_feedback.sql`, plus a check in `FeedbackService` (409) |
| Rating between 1 and 5 | `FeedbackRequest` validation (400) and `CHECK (rating BETWEEN 1 AND 5)` in the database |
| Deleting a request deletes its feedback | `ON DELETE CASCADE` |

`POST /api/requests/{id}/feedback` creates it. `GET /api/requests/{id}/feedback` returns it to anyone who may view the request, or `204 No Content` when nothing was submitted yet.

## Admin analytics

`GET /api/admin/analytics` (admin only) returns the numbers behind the Analytics screen: totals, requests by status, category and severity,
average time to resolve, rating distribution and average, requests created per day for the last 14 days, and a results table for each
maintenance staff member (assigned, active, completed, average rating). Each group is one SQL query in `ServiceRequestRepository` or
`FeedbackRepository`, and `AnalyticsService` assembles them.
