# Ashkan Industrial Suite — Phase 70

## Advanced Workflow & Business Process Automation

Version: 2.41.0

### Delivered
- Role-aware Approval Matrix enforcement for active workflow steps.
- Per-step SLA hours and due-date calculation.
- Delegation of pending requests to a named user.
- SLA escalation flagging for overdue pending requests.
- Request priority, delegated user and escalation state visible in the workflow screen.
- Added `WORKFLOW_DELEGATE` and `WORKFLOW_ESCALATE` permissions.
- Preserved existing workflow history and approval actions.
- Workflow request/action tables remain under the central Company / Branch / Unit scope layer.

### Security behavior
- Approval/rejection now requires the role assigned to the current workflow step.
- A delegated user may act on a request explicitly delegated to that username.
- `SUPER_ADMIN` remains unrestricted.
- Delegation and escalation are separately permissioned.

### Validation
- ZIP integrity checked after packaging.
- Core Java source was inspected for structural consistency.
- Maven build is not claimed because Maven/JavaFX dependencies are not installed in the authoring environment.
