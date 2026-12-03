# SPDX-License-Identifier: Apache-2.0
# Copyright 2026 Izzuddin Stonewall Slaton (with Gemini)

variable "project_id" {
  description = "Google Cloud / Firebase Project ID"
  type        = string
  default     = "gen-lang-client-0883918808"
}

variable "region" {
  description = "Default Google Cloud region"
  type        = string
  default     = "us-central1"
}

variable "android_package_name" {
  description = "Android applicationId registered with Firebase"
  type        = string
  default     = "com.aistudio.covenantwarp.kvrxnp"
}

variable "android_app_display_name" {
  description = "Display name of the Firebase Android App"
  type        = string
  default     = "iZ-MuZic Covenant WARP"
}

variable "enable_telemetry_apis" {
  description = "Enable Google Cloud OpenTelemetry, Trace, Monitoring, and Logging APIs"
  type        = bool
  default     = false
}

variable "enable_ml_models_bucket" {
  description = "Provision a GCS bucket for LiteRT / TensorFlow Lite model artifacts"
  type        = bool
  default     = false
}

variable "ml_models_bucket_name" {
  description = "Globally unique GCS bucket name for LiteRT / TensorFlow Lite model artifacts"
  type        = string
  default     = "iz-muzic-litert-models"
}
