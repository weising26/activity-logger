"""Activity Logger: log presets in the Activity Logger app on your phones.

Each config entry is one phone. Commands go through that phone's Home Assistant app, so they
work wherever the phone is.
"""

from __future__ import annotations

import voluptuous as vol

from homeassistant.config_entries import ConfigEntry
from homeassistant.const import Platform
from homeassistant.core import HomeAssistant, ServiceCall
from homeassistant.exceptions import ServiceValidationError
from homeassistant.helpers import config_validation as cv
from homeassistant.helpers import device_registry as dr
from homeassistant.helpers.typing import ConfigType

from .const import ATTR_DEVICE_ID, ATTR_PRESET, DOMAIN, SERVICE_LOG_PRESET
from .phone import async_log_preset

PLATFORMS = [Platform.BUTTON]

CONFIG_SCHEMA = cv.config_entry_only_config_schema(DOMAIN)

LOG_PRESET_SCHEMA = vol.Schema(
    {
        vol.Required(ATTR_DEVICE_ID): vol.All(cv.ensure_list, [cv.string]),
        vol.Required(ATTR_PRESET): vol.All(vol.Coerce(int), vol.Range(min=1, max=100)),
    }
)


async def async_setup(hass: HomeAssistant, config: ConfigType) -> bool:
    """Register the activity_logger.log_preset action."""

    async def log_preset(call: ServiceCall) -> None:
        registry = dr.async_get(hass)
        for device_id in call.data[ATTR_DEVICE_ID]:
            device = registry.async_get(device_id)
            entry = None
            if device is not None:
                entry = next(
                    (
                        e
                        for e in hass.config_entries.async_entries(DOMAIN)
                        if e.entry_id in device.config_entries
                    ),
                    None,
                )
            if entry is None:
                raise ServiceValidationError(
                    "Pick a phone added with the Activity Logger integration."
                )
            await async_log_preset(hass, entry, call.data[ATTR_PRESET])

    hass.services.async_register(DOMAIN, SERVICE_LOG_PRESET, log_preset, schema=LOG_PRESET_SCHEMA)
    return True


async def async_setup_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    """Set up one phone."""
    await hass.config_entries.async_forward_entry_setups(entry, PLATFORMS)
    entry.async_on_unload(entry.add_update_listener(_async_reload))
    return True


async def async_unload_entry(hass: HomeAssistant, entry: ConfigEntry) -> bool:
    """Remove one phone's buttons."""
    return await hass.config_entries.async_unload_platforms(entry, PLATFORMS)


async def _async_reload(hass: HomeAssistant, entry: ConfigEntry) -> None:
    """Rebuild the buttons after the key or presets change."""
    await hass.config_entries.async_reload(entry.entry_id)
