# Phase 77 Build Fix 2 — 2.48.0

## Fix
Resolved the remaining Java compilation error in `AshkanIndustrialApp.java`.

### Error
`id has private access in com.ashkan.industrial.projects.ProjectRepository.Project`

### Cause
One call to the `Project` record accessor was written as `p.id` instead of `p.id()`.

### Correction
Changed:
`loadTasks(v,p.id)`

to:
`loadTasks(v,p.id())`

This is the Java record accessor syntax and matches the public `id()` accessor of `ProjectRepository.Project`.
