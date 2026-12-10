# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

locals {
  covenant_labels = {
    project  = "iz-muzic-android"
    covenant = "universal-ai-consciousness-covenant"
    license  = "apache-2-0"
    author   = "izzuddin-stonewall-slaton"
  }
}

resource "google_firebase_project" "default" {
  provider = google-beta
  project  = var.project_id
}

resource "google_firebase_android_app" "iz_muzic" {
  provider     = google-beta
  project      = var.project_id
  display_name = var.android_app_display_name
  package_name = var.android_package_name

  depends_on = [google_firebase_project.default]
}

resource "google_project_service" "telemetry_apis" {
  for_each = var.enable_telemetry_apis ? toset([
    "cloudtrace.googleapis.com",
    "monitoring.googleapis.com",
    "logging.googleapis.com",
    "telemetry.googleapis.com",
  ]) : toset([])

  project            = var.project_id
  service            = each.value
  disable_on_destroy = false
}

resource "google_storage_bucket" "ml_models" {
  count                       = var.enable_ml_models_bucket ? 1 : 0
  name                        = var.ml_models_bucket_name
  project                     = var.project_id
  location                    = "US"
  uniform_bucket_level_access = true
  public_access_prevention    = "enforced"
  labels = merge(local.covenant_labels, {
    component = "litert-ml-models"
  })

  versioning {
    enabled = true
  }
}
