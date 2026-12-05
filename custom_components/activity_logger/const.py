"""Constants for the Activity Logger integration."""

import re

DOMAIN = "activity_logger"

CONF_PHONE_DEVICE_ID = "phone_device_id"
CONF_KEY = "key"
CONF_PRESETS = "presets"

# What the Activity Logger app on the phone listens for.
APP_PACKAGE = "com.wspai.activitylogger"
APP_ACTION = "com.wspai.activitylogger.LOG_PRESET"

# The app's key: 12 lowercase letters.
KEY_PATTERN = re.compile(r"^[a-z]{12}$")

MAX_PRESETS = 30

SERVICE_LOG_PRESET = "log_preset"
ATTR_DEVICE_ID = "device_id"
ATTR_PRESET = "preset"
