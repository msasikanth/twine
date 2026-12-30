/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */
package dev.sasikanth.rss.reader

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle

class LauncherActivity : Activity() {

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val launchIntent =
      Intent(this, MainActivity::class.java).apply {
        data = intent?.data
        intent?.extras?.let(::putExtras)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (((intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0) {
          addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
      }

    val options = ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
    startActivity(launchIntent, options)
    finish()
  }
}
