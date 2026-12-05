"""Sending a "log preset" command to a phone through its Home Assistant app."""

from __future__ import annotations

import re

from homeassistant.config_entries import ConfigEntry
from homeassistant.core import HomeAssistant
from homeassistant.exceptions import HomeAssistantError, ServiceValidationError
from homeassistant.helpers import device_registry as dr
from homeassistant.util import slugify

from .const import (
    APP_ACTION,
    APP_PACKAGE,
    CONF_KEY,
    CONF_PHONE_DEVICE_ID,
    CONF_PRESETS,
    MAX_PRESETS,
)

# A number in front of a preset name: "#2", "#2 ", "#2:", "2:", "2." or a bare "2". A number
# that's part of the name, as in "5k run", is kept.
_NUMBER_PREFIX = re.compile(r"^\s*(?:#\d+\s*[:.)-]?\s*|\d+\s*(?:[:.)-]\s*|$))")


def clean_preset_name(name: str) -> str:
    """The name without a leading number; empty if the line was only a number."""
    return _NUMBER_PREFIX.sub("", name, count=1).strip()


def parse_presets(text: str) -> list[str]:
    """Turn the form's text into preset names, one per non-blank line, in order.

    A leading number such as "#1" or "2:" is dropped, so the list can be typed either way.
    A line with only a number still counts as a preset, without a name.
    """
    lines = [line for line in text.splitlines() if line.strip()]
    return [clean_preset_name(line) for line in lines][: MAX_PRESETS + 1]


def button_name(number: int, name: str) -> str:
    """The button's name, such as "Log #1 Treadmill 5k", or "Log #1" for a preset without one."""
    return f"Log #{number} {clean_preset_name(name)}".strip()


def notify_service_for_device(hass: HomeAssistant, device_id: str) -> str | None:
    """Return the Home Assistant app's notify action for a phone, such as mobile_app_my_phone."""
    device = dr.async_get(hass).async_get(device_id)
    if device is None:
        return None
    for entry_id in device.config_entries:
        entry = hass.config_entries.async_get_entry(entry_id)
        if entry is None or entry.domain != "mobile_app":
            continue
        service = f"mobile_app_{slugify(entry.data.get('device_name', ''))}"
        if hass.services.has_service("notify", service):
            return service
    return None


def phone_name(hass: HomeAssistant, device_id: str) -> str:
    """The phone's name as Home Assistant shows it."""
    device = dr.async_get(hass).async_get(device_id)
    if device is None:
        return "phone"
    return device.name_by_user or device.name or "phone"


async def async_log_preset(hass: HomeAssistant, entry: ConfigEntry, number: int) -> None:
    """Ask the phone in [entry] to log preset [number] (1 = the first preset in the app)."""
    presets: list[str] = entry.options.get(CONF_PRESETS, [])
    if not 1 <= number <= len(presets):
        raise ServiceValidationError(
            f"{entry.title} has presets 1 to {len(presets)}, not {number}."
        )
    service = notify_service_for_device(hass, entry.data[CONF_PHONE_DEVICE_ID])
    if service is None:
        raise HomeAssistantError(
            f"Can't reach {entry.title}: its Home Assistant app notify action wasn't found."
        )
    await hass.services.async_call(
        "notify",
        service,
        {
            "message": "command_broadcast_intent",
            "data": {
                "intent_package_name": APP_PACKAGE,
                "intent_action": APP_ACTION,
                "intent_extras": f"key:{entry.options[CONF_KEY]}:String,preset:{number}",
            },
        },
        blocking=True,
    )
