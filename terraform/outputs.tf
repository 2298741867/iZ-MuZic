# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

output "android_app_id" {
  description = "Registered Firebase Android App ID"
  value       = google_firebase_android_app.iz_muzic.app_id
}

output "ml_models_bucket_url" {
  description = "GCS LiteRT / TensorFlow Lite model artifacts bucket URL when enable_ml_models_bucket = true"
  value       = var.enable_ml_models_bucket ? google_storage_bucket.ml_models[0].url : null
}

output "telemetry_apis_enabled" {
  description = "Enabled Google Cloud OpenTelemetry and observability APIs"
  value       = keys(google_project_service.telemetry_apis)
}
