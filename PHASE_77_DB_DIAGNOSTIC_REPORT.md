# Phase 77 Database Diagnostic Hotfix

This hotfix separates Database.initialize() from IdentityRepository.seed() and prints the full startup exception to stderr. The previous build only showed the generic database message while Maven reported BUILD SUCCESS because the JavaFX application caught the exception.

No database file is deleted, renamed, or recreated by this hotfix.
