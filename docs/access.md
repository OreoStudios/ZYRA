# Customer access foundation

CustomerAccess checks a trusted Discord-to-customer mapping and a matching CustomiZer entitlement.
Missing, revoked, expired, wrong-product or foreign licenses are denied. Directory failures fail closed.
A null expiry represents a lifetime entitlement in this prototype contract.

The caller must authenticate Discord identity before invoking this component. Never trust a Discord
ID from arbitrary HTTP request bodies. The Directory interface is not an implemented license API.
The product identifier and lifetime representation must be reconciled with the actual Oreo Studios
license system. OAuth/account linking, signed bot requests, persistent mappings, replay protection,
license service integration, audit logging and enforcement on every workspace and generation endpoint
remain pending. No license credentials or proprietary source are committed.
