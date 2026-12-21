# Isolated Minecraft test runner foundation

SandboxPlan constructs argument vectors for a disposable Docker job using a trusted digest-pinned
image, no network, read-only root, non-root user, dropped capabilities, resource limits and a
read-only staged pack mount. Initial limits: 2 CPUs, 2 GiB RAM, 256 PIDs, 180 seconds.
The timeout is metadata only; this component does not execute commands.

A dedicated worker must verify that the staged pack is an authorized regular file in a private
staging directory, reject symlinks, enforce timeouts and bounded logs, remove containers on every
exit path and apply concurrency quotas. Never expose Docker socket access to the AI or web API.
Use a dedicated isolated host or stronger sandbox for untrusted workloads.

The trusted test image must contain a licensed, version-pinned Minecraft server and CustomiZer,
with EULA acceptance handled by the operator. No proprietary binaries are committed.
A trusted test harness must assert plugin enablement, pack loading and actual requested mechanics;
startup logs alone are insufficient. Image construction, execution, cleanup, runtime assertions,
log handling and live tests remain pending.
