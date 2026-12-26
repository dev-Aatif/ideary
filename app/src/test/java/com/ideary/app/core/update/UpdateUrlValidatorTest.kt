package com.ideary.app.core.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateUrlValidatorTest {

    @Test
    fun isAllowedApiUrl_acceptsOnlyHttpsApiGitHubCom() {
        assertTrue(UpdateUrlValidator.isAllowedApiUrl("https://api.github.com/repos/dev-Aatif/ideary/releases/latest"))
        assertTrue(UpdateUrlValidator.isAllowedApiUrl("HTTPS://API.GITHUB.COM/repos/dev-Aatif/ideary/releases/latest"))

        assertFalse(UpdateUrlValidator.isAllowedApiUrl("http://api.github.com/repos/dev-Aatif/ideary/releases/latest"))
        assertFalse(UpdateUrlValidator.isAllowedApiUrl("https://github.com/dev-Aatif/ideary/releases/latest"))
        assertFalse(UpdateUrlValidator.isAllowedApiUrl("https://api.github.com.evil.example/repos/dev-Aatif/ideary/releases/latest"))
        assertFalse(UpdateUrlValidator.isAllowedApiUrl("https://evil.example/api.github.com"))
        assertFalse(UpdateUrlValidator.isAllowedApiUrl("not a url"))
        assertFalse(UpdateUrlValidator.isAllowedApiUrl(""))
    }

    @Test
    fun isAllowedDownloadUrl_acceptsOnlyAllowlistedHttpsHosts() {
        assertTrue(UpdateUrlValidator.isAllowedDownloadUrl("https://github.com/dev-Aatif/ideary/releases/download/v1.0.0/app.apk"))
        assertTrue(UpdateUrlValidator.isAllowedDownloadUrl("https://objects.githubusercontent.com/bucket/app.apk"))
        assertTrue(UpdateUrlValidator.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/bucket/app.apk"))
        assertTrue(UpdateUrlValidator.isAllowedDownloadUrl("https://github-releases.githubusercontent.com/bucket/app.apk"))

        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl("http://github.com/dev-Aatif/ideary/releases/download/v1.0.0/app.apk"))
        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl("https://api.github.com/repos/dev-Aatif/ideary/releases/assets/1"))
        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl("https://objects.githubusercontent.com.evil.example/app.apk"))
        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl("https://evil.example/app.apk"))
        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl("not a url"))
        assertFalse(UpdateUrlValidator.isAllowedDownloadUrl(""))
    }
}
