package com.example.ui

import android.content.Context
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.ImageRequest
import coil.request.Options
import com.example.data.PhotoVault
import java.io.File
import java.io.IOException
import okio.Buffer

/** A foto de um leitor guardada na pasta do app, que pode estar cifrada. */
internal data class ReaderPhoto(val file: File)

/** Abre a foto na memória para o Coil mostrar. Nada aberto vai para o disco: o cache em disco dele é só do que vem da internet. */
private class ReaderPhotoFetcher(private val photo: ReaderPhoto, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bytes = PhotoVault.of(options.context).read(photo.file) ?: throw IOException("A foto não pode ser lida.")
        return SourceResult(ImageSource(Buffer().write(bytes), options.context), "image/jpeg", DataSource.DISK)
    }

    object Factory : Fetcher.Factory<ReaderPhoto> {
        override fun create(data: ReaderPhoto, options: Options, imageLoader: ImageLoader): Fetcher = ReaderPhotoFetcher(data, options)
    }
}

/** O pedido para o Coil. Cada foto nova tem um caminho novo, então o caminho serve de chave na memória. */
internal fun readerPhotoRequest(context: Context, file: File): ImageRequest = ImageRequest.Builder(context)
    .data(ReaderPhoto(file)).fetcherFactory(ReaderPhotoFetcher.Factory).memoryCacheKey("leitor:${file.path}").build()
