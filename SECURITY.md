# Security policy

This experimental beta is maintained by Robert Schryvers. Please report suspected vulnerabilities privately.

On GitHub, open the repository’s **Security** tab and choose **Report a vulnerability** when private reporting is enabled. If the option is unavailable, request a private reporting channel from [Gladiorum](https://github.com/Gladiorum) without posting the finding. Use public issues for ordinary bugs that do not disclose sensitive information.

Include the affected revision or version, Android and controller versions, the observed impact, and the smallest synthetic evidence you can share privately. Remove live aircraft or operator identifiers, locations, credentials, and device logs containing personal information. Do not test on third-party systems or transmit malformed radio traffic to demonstrate a finding.

The maintainer will review reports and coordinate disclosure. Findings inherited from the OpenDroneID Receiver or a third-party component may be referred privately to the appropriate maintainers.

## Audit scope and limitations

The beta review covered packet and transport parsing, scanner and map lifecycle, retention limits, capture and export handling, Android backup and cleartext policy, dependency advisories, and source-history privacy. The review led to complete packet-pack validation before updating tracks, bounded track and history retention, spreadsheet-safe CSV fields, and export through a user-selected Android document. The review used static inspection, synthetic decoder tests, and emulator tests. Live radio and sustained foreground validation remain pending.

The pinned Android Gradle Plugin build classpath has advisory matches whose applicability remains unresolved. Build from trusted source. The public history omits the historical Maps SDK credential-shaped resource and legacy reception proof images. Author names and applicable attribution remain in the sanitized history. The original upstream repository retains its own history.
