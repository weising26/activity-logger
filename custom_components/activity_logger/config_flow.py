"""Adding a phone, and changing its key or presets later."""

from __future__ import annotations

from typing import Any

import voluptuous as vol

from homeassistant.config_entries import ConfigEntry, ConfigFlow, ConfigFlowResult, OptionsFlow
from homeassistant.core import HomeAssistant, callback
from homeassistant.helpers.selector import (
    DeviceSelector,
    DeviceSelectorConfig,
    TextSelector,
    TextSelectorConfig,
)

from .const import (
    CONF_KEY,
    CONF_PHONE_DEVICE_ID,
    CONF_PRESETS,
    DOMAIN,
    KEY_PATTERN,
    MAX_PRESETS,
)
from .phone import notify_service_for_device, parse_presets, phone_name

KEY_AND_PRESETS = {
    vol.Required(CONF_KEY): TextSelector(),
    vol.Required(CONF_PRESETS): TextSelector(TextSelectorConfig(multiline=True)),
}


def _check_key_and_presets(user_input: dict[str, Any]) -> tuple[dict[str, str], dict[str, Any]]:
    """Return form errors, and the cleaned-up key and presets to store."""
    errors: dict[str, str] = {}
    key = user_input[CONF_KEY].strip().lower()
    presets = parse_presets(user_input[CONF_PRESETS])
    if not KEY_PATTERN.fullmatch(key):
        errors[CONF_KEY] = "invalid_key"
    if not presets:
        errors[CONF_PRESETS] = "no_presets"
    elif len(presets) > MAX_PRESETS:
        errors[CONF_PRESETS] = "too_many_presets"
    return errors, {CONF_KEY: key, CONF_PRESETS: presets}


class ActivityLoggerConfigFlow(ConfigFlow, domain=DOMAIN):
    """Add one phone."""

    VERSION = 1

    async def async_step_user(self, user_input: dict[str, Any] | None = None) -> ConfigFlowResult:
        errors: dict[str, str] = {}
        if user_input is not None:
            device_id = user_input[CONF_PHONE_DEVICE_ID]
            await self.async_set_unique_id(device_id)
            self._abort_if_unique_id_configured()
            errors, options = _check_key_and_presets(user_input)
            if not errors and notify_service_for_device(self.hass, device_id) is None:
                errors["base"] = "no_notify"
            if not errors:
                return self.async_create_entry(
                    title=f"Activity Logger {phone_name(self.hass, device_id)}",
                    data={CONF_PHONE_DEVICE_ID: device_id},
                    options=options,
                )

        schema = vol.Schema(
            {
                vol.Required(CONF_PHONE_DEVICE_ID): DeviceSelector(
                    DeviceSelectorConfig(integration="mobile_app")
                ),
                **KEY_AND_PRESETS,
            }
        )
        return self.async_show_form(
            step_id="user",
            data_schema=self.add_suggested_values_to_schema(schema, user_input or {}),
            errors=errors,
        )

    @staticmethod
    @callback
    def async_get_options_flow(config_entry: ConfigEntry) -> OptionsFlow:
        return ActivityLoggerOptionsFlow()


class ActivityLoggerOptionsFlow(OptionsFlow):
    """Change a phone's key or presets."""

    async def async_step_init(self, user_input: dict[str, Any] | None = None) -> ConfigFlowResult:
        errors: dict[str, str] = {}
        if user_input is not None:
            errors, options = _check_key_and_presets(user_input)
            if not errors:
                return self.async_create_entry(data=options)
            suggested = user_input
        else:
            suggested = {
                CONF_KEY: self.config_entry.options.get(CONF_KEY, ""),
                CONF_PRESETS: "\n".join(self.config_entry.options.get(CONF_PRESETS, [])),
            }
        return self.async_show_form(
            step_id="init",
            data_schema=self.add_suggested_values_to_schema(vol.Schema(KEY_AND_PRESETS), suggested),
            errors=errors,
        )
