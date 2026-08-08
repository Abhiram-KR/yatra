package com.echo.yatra.network

import com.echo.yatra.model.ApiResponse
import com.echo.yatra.model.SearchRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST


interface SpotApi {

    @POST("search")
    suspend fun search(

        @Body request: SearchRequest

    ): Response<ApiResponse>

}