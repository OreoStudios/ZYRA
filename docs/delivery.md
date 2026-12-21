# Delivery and revision planning

DeliveryPlanner prepares a private attachment payload only when trusted revision metadata
matches the authenticated owner, workspace, artifact SHA-256 and runtime verification status.
The initial attachment cap is 8 MiB. New revisions link to their parent and cannot inherit
runtime verification. The planner does not mutate prior revisions.

This is a pure planning component. The verification enum must be populated exclusively
by a trusted runtime worker and persisted server-side; never accept it from a customer or AI.
STRUCTURAL_ONLY is a placeholder for an unverified new revision, not evidence of validation.
Actual ZIP validation, immutable artifact persistence, authenticated Discord account mapping,
OWCord attachment upload, private thread routing, retries, idempotency and end-to-end testing
remain pending. No Discord messages are sent by this component.
