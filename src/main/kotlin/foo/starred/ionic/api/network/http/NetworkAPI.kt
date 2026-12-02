package foo.starred.ionic.api.network.http

import foo.starred.ionic.Ionic
import foo.starred.kontext.api.network.WebUtils

object NetworkAPI : WebUtils(Ionic.Data.name, Ionic.LOGGER)
