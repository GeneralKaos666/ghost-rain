# Ghost Rain R8 configuration.
#
# No custom keep rules are required: manifest-declared components
# (SettingsActivity, MatrixWallpaperService) are kept by AGP, and Compose,
# DataStore and lifecycle ship their own consumer rules. Layouts are parsed by
# LayoutsRepo without reflection, so nothing needs a keep annotation.
