/*
 * Tinc Mesh VPN: Android client and user interface
 * Copyright (C) 2017-2026 Euxane P. TRAN-GIRARD
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.pacien.tincapp.ui.netlist.configure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.pacien.tincapp.R
import org.pacien.tincapp.ui.common.autoFocus
import org.pacien.tincapp.ui.theme.ActivityHorizontalMargin
import org.pacien.tincapp.ui.theme.ActivityVerticalMargin

/**
 * Editor for the single-file profile (`config.toml`) understood by the
 * mayipashu/tinc fork.
 *
 * The whole network description lives in one text document: node identity,
 * shared secret, peers and discovery sources. Saving runs the daemon's own
 * `tinc up --config` to materialise tinc.conf and the hosts directory, then derives the
 * Android interface settings from the same document.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorScreen(
  viewModel: ConfigureViewModel,
  onDone: () -> Unit
) {
  var netName by remember { mutableStateOf("") }
  var profile by remember { mutableStateOf("") }
  val submit = { viewModel.createFromProfile(netName.trim(), profile) }

  ConfigureToolsState(viewModel, onSuccess = onDone)

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.configure_profile_title)) },
        navigationIcon = {
          IconButton(onClick = onDone) {
            Icon(
              imageVector = Icons.Default.ArrowBack,
              contentDescription = stringResource(R.string.generic_action_cancel)
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.primary,
          titleContentColor = MaterialTheme.colorScheme.onPrimary,
          navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
        )
      )
    }
  ) { paddingValues ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .padding(horizontal = ActivityHorizontalMargin, vertical = ActivityVerticalMargin)
    ) {
      OutlinedTextField(
        value = netName,
        onValueChange = { netName = it },
        label = { Text(stringResource(R.string.configure_profile_net_name_hint)) },
        modifier = Modifier.fillMaxWidth().autoFocus(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
      )

      Spacer(modifier = Modifier.height(12.dp))

      Text(
        text = stringResource(R.string.configure_profile_body_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      Spacer(modifier = Modifier.height(8.dp))

      OutlinedTextField(
        value = profile,
        onValueChange = { profile = it },
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f),
        textStyle = MaterialTheme.typography.bodySmall.copy(
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
          lineHeight = 16.sp
        ),
        placeholder = { Text(SAMPLE_PROFILE, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
      )

      Spacer(modifier = Modifier.height(12.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        TextButton(onClick = { profile = SAMPLE_PROFILE }) {
          Text(stringResource(R.string.configure_profile_action_sample))
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
          onClick = submit,
          enabled = netName.isNotBlank() && profile.isNotBlank()
        ) {
          Text(stringResource(R.string.configure_profile_action_create))
        }
      }
    }
  }
}

/**
 * Minimal starting point: one node, one peer, one discovery source, shared
 * secret authentication and TCP-only transport (the combination that works
 * through most NAT setups).
 */
private val SAMPLE_PROFILE = """
[node]
Name = phone
Address = 10.9.0.3/24

[network]
Mode = router
Port = 655
Secret = change-me
TCPOnly = yes
AdvertiseRoutes = yes

[peer]
Name = hub
Address = 203.0.113.20:65535

[discovery]
URL = txt://vpn.example.com

[interface]
# Optional: routes and DNS for the Android VPN interface.
# Route = 10.9.0.0/24
# DNSServer = 10.9.0.1
# MTU = 1400
""".trimIndent()
