# Phase 77 Database Initialization Fix

Version: 2.48.0

## Root cause
`Database.initialize()` executes `schema.sql` using a simple `sql.split(";")` strategy. The schema contained SQLite trigger definitions whose bodies contain internal semicolons. This split a trigger into incomplete SQL statements and caused the startup dialog to report a generic database error.

## Fix
The duplicate audit trigger definitions were removed from `schema.sql`. `Database.initialize()` already creates these same triggers with complete `Statement.execute(...)` calls, so trigger creation remains enforced for both fresh and existing SQLite databases without relying on the unsafe semicolon splitter.

## Result
The schema can now be executed by the existing initialization strategy without breaking on the audit trigger bodies.
