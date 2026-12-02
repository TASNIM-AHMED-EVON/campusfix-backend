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
